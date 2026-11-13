import glob
import os
import numpy as np
import pandas as pd
import tensorflow as tf
from sklearn.metrics import classification_report

WINDOW_SIZE = 100        # 2.0 seconds at 50 Hz
STEP_STRIDE = 25         # 0.5 second sliding stride
NUM_FEATURES = 4         # [vertical_accel_mps2, lateral_accel_mps2, yaw_rate_deg_s, speed_kmh]

CLASS_NAMES = [
    "NORMAL",
    "POTHOLE",
    "SPEED_BREAKER",
    "ROUGH_PATCH",
    "HARD_BRAKE",
    "ABNORMAL_SWERVING",
    "RECKLESS",
]
LABEL_TO_INDEX = {name: idx for idx, name in enumerate(CLASS_NAMES)}

# Normalization constants (must match ImuRoadEventClassifier.kt on Android)
FEATURE_MEAN = np.array([0.0, 0.0, 0.0, 55.0], dtype=np.float32)
FEATURE_STD = np.array([6.0, 4.0, 25.0, 30.0], dtype=np.float32)


def generate_synthetic_bootstrap_drives(num_drives: int = 8, rows_per_drive: int = 4500) -> list[pd.DataFrame]:
    """
    Generates realistic physics-simulated 50Hz drive DataFrames if real CSV logs are not present yet,
    allowing immediate compilation and end-to-end TFLite testing on Android.
    """
    rng = np.random.default_rng(42)
    drives = []

    for d_idx in range(num_drives):
        t = np.arange(rows_per_drive) * 20
        v_accel = rng.normal(0.0, 0.85, size=rows_per_drive).astype(np.float32)
        l_accel = rng.normal(0.0, 0.65, size=rows_per_drive).astype(np.float32)
        yaw = rng.normal(0.0, 2.2, size=rows_per_drive).astype(np.float32)
        speed = rng.uniform(35.0, 85.0, size=rows_per_drive).astype(np.float32)
        labels = np.array(["NORMAL"] * rows_per_drive, dtype=object)

        for start in range(150, rows_per_drive - 150, 220):
            event_type = CLASS_NAMES[(start // 220 + d_idx) % len(CLASS_NAMES)]
            if event_type == "POTHOLE":
                # Sharp, asymmetric 180ms high-frequency vertical spike
                v_accel[start : start + 12] += rng.uniform(11.5, 18.0, size=12) * np.sin(np.linspace(0, 3 * np.pi, 12))
                labels[start - 10 : start + 40] = "POTHOLE"
            elif event_type == "SPEED_BREAKER":
                # Smooth 600ms double-crest vertical oscillation
                v_accel[start : start + 30] += rng.uniform(10.0, 16.5) * np.sin(np.linspace(0, 2 * np.pi, 30))
                labels[start - 10 : start + 50] = "SPEED_BREAKER"
            elif event_type == "ROUGH_PATCH":
                v_accel[start : start + 75] += rng.normal(0.0, 5.2, size=75)
                labels[start : start + 75] = "ROUGH_PATCH"
            elif event_type == "HARD_BRAKE":
                l_accel[start : start + 45] -= rng.uniform(5.2, 8.5, size=45)
                labels[start : start + 55] = "HARD_BRAKE"
            elif event_type == "ABNORMAL_SWERVING":
                yaw[start : start + 70] += 36.0 * np.sin(np.linspace(0, 4 * np.pi, 70))
                labels[start : start + 75] = "ABNORMAL_SWERVING"
            elif event_type == "RECKLESS":
                speed[start : start + 75] = rng.uniform(112.0, 138.0, size=75)
                yaw[start : start + 50] += rng.choice([-32.0, 32.0], size=50)
                labels[start : start + 75] = "RECKLESS"

        df = pd.DataFrame({
            "timestamp_ms": t,
            "vertical_accel_mps2": v_accel,
            "lateral_accel_mps2": l_accel,
            "yaw_rate_deg_s": yaw,
            "speed_kmh": speed,
            "label": labels,
        })
        drives.append(df)
    return drives


def extract_windows_from_drives(drives: list[pd.DataFrame]) -> tuple[np.ndarray, np.ndarray]:
    x_list, y_list = [], []
    feature_cols = ["vertical_accel_mps2", "lateral_accel_mps2", "yaw_rate_deg_s", "speed_kmh"]

    for df in drives:
        feats = df[feature_cols].to_numpy(dtype=np.float32)
        feats_norm = (feats - FEATURE_MEAN) / FEATURE_STD
        raw_labels = df["label"].astype(str).str.upper().to_numpy()

        for i in range(0, len(df) - WINDOW_SIZE, STEP_STRIDE):
            window_x = feats_norm[i : i + WINDOW_SIZE]
            window_labels = raw_labels[i : i + WINDOW_SIZE]

            non_normal = [lbl for lbl in window_labels if lbl != "NORMAL" and lbl in LABEL_TO_INDEX]
            if len(non_normal) >= 10:
                majority_label = max(set(non_normal), key=non_normal.count)
                y_idx = LABEL_TO_INDEX[majority_label]
            else:
                y_idx = 0

            x_list.append(window_x)
            y_list.append(y_idx)

    return np.array(x_list, dtype=np.float32), np.array(y_list, dtype=np.int32)


def build_1d_cnn_model() -> tf.keras.Model:
    inputs = tf.keras.Input(shape=(WINDOW_SIZE, NUM_FEATURES), name="imu_window_input")
    x = tf.keras.layers.Conv1D(24, kernel_size=5, padding="same", activation="relu")(inputs)
    x = tf.keras.layers.MaxPooling1D(pool_size=2)(x)
    x = tf.keras.layers.Conv1D(32, kernel_size=5, padding="same", activation="relu")(x)
    x = tf.keras.layers.MaxPooling1D(pool_size=2)(x)
    x = tf.keras.layers.Conv1D(48, kernel_size=3, padding="same", activation="relu")(x)
    x = tf.keras.layers.GlobalAveragePooling1D()(x)
    x = tf.keras.layers.Dropout(0.25)(x)
    outputs = tf.keras.layers.Dense(len(CLASS_NAMES), activation="softmax", name="class_probs")(x)

    model = tf.keras.Model(inputs=inputs, outputs=outputs, name="hearway_imu_1d_cnn")
    model.compile(
        optimizer=tf.keras.optimizers.Adam(learning_rate=1e-3),
        loss="sparse_categorical_crossentropy",
        metrics=["accuracy"],
    )
    return model


def main() -> None:
    csv_files = sorted(glob.glob("./csv_drives/*.csv"))
    if len(csv_files) >= 2:
        print(f"Found {len(csv_files)} real drive CSV files. Loading...")
        all_drives = [pd.read_csv(f) for f in csv_files]
    else:
        print("No ./csv_drives/*.csv found yet -> Bootstrapping physics-simulated drives...")
        all_drives = generate_synthetic_bootstrap_drives(num_drives=8)

    # Hold out WHOLE drives (last 2 drives) rather than random rows to avoid inflated accuracy
    train_drives = all_drives[:-2]
    val_drives = all_drives[-2:]

    x_train, y_train = extract_windows_from_drives(train_drives)
    x_val, y_val = extract_windows_from_drives(val_drives)

    print(f"Train windows: {x_train.shape} | Held-out Drive Val windows: {x_val.shape}")

    model = build_1d_cnn_model()
    model.fit(
        x_train,
        y_train,
        validation_data=(x_val, y_val),
        epochs=14,
        batch_size=32,
        verbose=1,
    )

    val_preds = np.argmax(model.predict(x_val), axis=1)
    print("\n=== Held-Out Drive Classification Report ===")
    print(classification_report(y_val, val_preds, target_names=CLASS_NAMES, digits=3))

    # Convert to Float16 Quantized TFLite (~30 KB)
    converter = tf.lite.TFLiteConverter.from_keras_model(model)
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    converter.target_spec.supported_types = [tf.float16]
    tflite_bytes = converter.convert()

    out_dir = "../core/src/main/assets"
    os.makedirs(out_dir, exist_ok=True)
    out_path = os.path.join(out_dir, "imu_road_event.tflite")
    with open(out_path, "wb") as f:
        f.write(tflite_bytes)

    print(f"Saved quantized TFLite model ({len(tflite_bytes) / 1024:.1f} KB) -> {out_path}")


if __name__ == "__main__":
    main()
