import argparse
import glob
import os
import sys
import numpy as np
import pandas as pd
import tensorflow as tf
from sklearn.metrics import classification_report

WINDOW_SIZE = 100
STEP_STRIDE = 25
NUM_FEATURES = 4

CLASS_NAMES = [
    "NORMAL",
    "POTHOLE",
    "SPEED_BREAKER",
    "ROUGH_PATCH",
    "HARD_BRAKE",
    "ABNORMAL_SWERVING",
]
LABEL_TO_INDEX = {name: idx for idx, name in enumerate(CLASS_NAMES)}

FEATURE_MEAN = np.array([0.0, 0.0, 0.0, 55.0], dtype=np.float32)
FEATURE_STD = np.array([6.0, 4.0, 25.0, 30.0], dtype=np.float32)


def extract_windows_from_drives(drives: list[pd.DataFrame]) -> tuple[np.ndarray, np.ndarray]:
    x_list, y_list = [], []
    feature_cols = ["vertical_accel_mps2", "lateral_accel_mps2", "yaw_rate_deg_s", "speed_kmh"]

    for df in drives:
        if len(df) < WINDOW_SIZE:
            continue
        feats = df[feature_cols].to_numpy(dtype=np.float32)
        feats_norm = (feats - FEATURE_MEAN) / FEATURE_STD
        raw_labels = df["label"].astype(str).str.upper().to_numpy()

        for i in range(0, len(df) - WINDOW_SIZE + 1, STEP_STRIDE):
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
    parser = argparse.ArgumentParser(description="Train HearWay 1D-CNN IMU Classifier on real drive CSVs.")
    parser.add_argument("--csv-dir", default="./csv_drives", help="Folder containing labeled drive CSVs.")
    args = parser.parse_args()

    csv_files = sorted(glob.glob(os.path.join(args.csv_dir, "*.csv")))
    if len(csv_files) < 2:
        print(
            f"ERROR: Found {len(csv_files)} CSV files in {args.csv_dir}. "
            "At least 2 separate recorded drives (1 train, 1 held-out validation) are required "
            "so we never ship a model trained on synthetic data."
        )
        sys.exit(1)

    all_drives = [pd.read_csv(f) for f in csv_files]
    # Works cleanly for 2 files (1 train, 1 val) or N files (N-1 or N-2 train, 1-2 val)
    val_count = 1 if len(all_drives) < 4 else 2
    train_drives = all_drives[:-val_count]
    val_drives = all_drives[-val_count:]

    x_train, y_train = extract_windows_from_drives(train_drives)
    x_val, y_val = extract_windows_from_drives(val_drives)

    if len(x_train) == 0 or len(x_val) == 0:
        print("ERROR: CSV files do not contain enough rows (minimum 100 rows per drive).")
        sys.exit(1)

    print(f"Loaded {len(train_drives)} train drives ({x_train.shape}) and {len(val_drives)} val drives ({x_val.shape})")

    model = build_1d_cnn_model()
    model.fit(x_train, y_train, validation_data=(x_val, y_val), epochs=14, batch_size=32, verbose=1)

    val_preds = np.argmax(model.predict(x_val), axis=1)
    present_labels = sorted(list(set(y_val) | set(val_preds)))
    present_names = [CLASS_NAMES[i] for i in present_labels]
    print("\n=== Held-Out Drive Classification Report ===")
    print(classification_report(y_val, val_preds, labels=present_labels, target_names=present_names, digits=3))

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
