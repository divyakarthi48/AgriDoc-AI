# AgriDoc AI

An **offline Android app** that identifies likely diseases from a photo of a crop leaf, estimates how severe the damage is, and gives basic treatment advice in **English and Tamil**.

Built as an internship project: *Plant Disease Detection System, an image classification application that identifies possible plant diseases from leaf images using machine learning / deep learning.*

> **Important:** AgriDoc AI gives an AI suggestion, not a confirmed diagnosis. For serious crop problems, consult your local agriculture officer. Chemical names in the app are general information only. Follow the product label and expert advice.

---

## Screenshots

<img src="screenshots/home.jpeg" width="250"> <img src="screenshots/result.jpeg" width="250"> <img src="screenshots/history.jpeg" width="250">
---

## Features

| Feature | What it does |
|---|---|
| **Fully offline** | The model runs on the phone. No internet, server or account is needed. |
| **English and Tamil** | The whole app, including disease names and care tips, switches between the two languages. |
| **Leaf classification** | Identifies **38 classes** across **6 crops** (diseases, pests, viruses, nutrient problems, and healthy leaves). |
| **Confidence score** | Shows High / Medium confidence with a percentage. Below a threshold the app says **"Not sure, please retake the photo"** instead of guessing. |
| **Image-quality guidance** | Warns about blurry, too dark, too bright or too small photos, and about photos with no leaf in them. |
| **Wrong-crop detection** | If the photo looks like a different crop than the one selected, the app suggests switching ("Check as Paddy"). |
| **Disease severity estimate** | Estimates the share of the leaf that looks affected (Mild / Moderate / Severe) from leaf colour. |
| **Treatment advice** | Care tips and commonly advised chemical options for each class, in both languages. |
| **Prediction history** | Saves past results with thumbnails, on the phone only. |
| **Feedback loop** | 👍 / 👎 on each result. A 👎 asks for the real problem. Feedback can be exported as a zip (photos + labels) to improve the model. |

### Supported crops and classes

| Crop | Classes |
|---|---|
| **Paddy** (8) | Bacterial leaf blight, bacterial leaf streak, blast, brown spot, downy mildew, hispa (pest), tungro (virus), healthy |
| **Banana** (9) | Bract mosaic virus, Cordana leaf spot, Moko, Panama wilt, Pestalotiopsis, Sigatoka, YB Sigatoka, insect pest, healthy |
| **Groundnut** (6) | Early leaf spot, late leaf spot, early rust, rust, nutrition deficiency, healthy |
| **Chilli** (6) | Anthracnose, leaf curl (virus), leaf spot, whitefly (pest), yellowish leaves (nutrient), healthy |
| **Radish** (5) | Black leaf spot, downy mildew, flea beetle (pest), mosaic (virus), healthy |
| **Cauliflower** (4) | Bacterial spot rot, black rot, downy mildew, healthy |

---

## How it works

1. The user selects a crop and takes or picks a leaf photo.
2. **Quality check** (plain pixel maths): sharpness (Laplacian variance), brightness, and how much of the photo is leaf-coloured / green.
3. **Classifier:** a MobileNetV3Large model (TensorFlow Lite) gives probabilities for all 38 classes.
4. **Crop filter:** probabilities are restricted to the selected crop and re-normalised. The app also checks how much of the model's belief is on the selected crop, which is how wrong-crop and non-leaf photos are caught.
5. **Decision:** if confidence is below 0.7, or the model puts too little belief on the selected crop, the app answers "Not sure".
6. **Severity:** the share of leaf pixels with a diseased colour (yellow, brown, rust, dark spots) compared with healthy green.
7. **Advice** is read from `advice.json` in the app's assets (English and Tamil).

---

## Tech stack

| Part | Technology |
|---|---|
| Model training | Python, TensorFlow / Keras, Google Colab (T4 GPU) |
| Model | MobileNetV3Large, transfer learning, two-stage fine-tuning, class weights, data augmentation |
| Model format | TensorFlow Lite (about 3.3 MB, 224x224 RGB input) |
| On-device runtime | LiteRT (`com.google.ai.edge.litert:litert:2.3.0`) |
| App | Kotlin, Jetpack Compose, Material 3 (minSdk 26) |
| Storage | JSON files and SharedPreferences in app-private storage |

---

## Project structure

```
AgriDoc-AI/
├── app/
│   └── src/main/
│       ├── assets/
│       │   ├── plant_disease.tflite     # the trained model
│       │   ├── labels.json              # class names (crop__disease)
│       │   └── advice.json              # names and care tips, English + Tamil
│       ├── java/.../agridocai/
│       │   ├── MainActivity.kt          # screens (Home, Result, History) and UI
│       │   ├── Classifier.kt            # runs the TFLite model
│       │   ├── QualityCheck.kt          # blur / brightness / no-leaf checks
│       │   ├── Severity.kt              # severity estimate
│       │   ├── Advice.kt                # loads advice.json
│       │   ├── History.kt               # saved results
│       │   └── Feedback.kt              # thumbs feedback + export
│       └── res/xml/file_paths.xml       # FileProvider paths (camera, sharing)
├── training/
│   ├── prepare_dataset.py               # merges datasets into train/val/test folders
│   ├── convert_yolo_to_classes.py       # converts a YOLO-format dataset to class folders
│   └── (Colab training notebook)
└── README.md
```

---

## Run the app

1. Install **Android Studio**.
2. Clone this repository and open it in Android Studio. Wait for Gradle to sync.
3. Connect an Android phone (Android 8.0 / API 26 or higher) with USB debugging on, or start an emulator.
4. Click **Run**.

The model files are already in `app/src/main/assets`, so no extra download is needed.

---

## Train the model yourself

The training scripts are written for **Google Colab**, so paths such as `/content/...` and Google Drive need changing if you run them elsewhere.

1. Download the datasets (see *Datasets and credits* below): the paddy images from Kaggle and the multi-crop dataset from Mendeley Data.
2. Convert the YOLO-format dataset into one folder per class: `python training/convert_yolo_to_classes.py`.
3. Build the combined dataset: `python training/prepare_dataset.py`. This creates `dataset/train`, `val` and `test` with folders named `crop__disease`. Classes with fewer than 60 images are dropped, and each class is capped at 1,500 images.
4. Train MobileNetV3Large in Colab (the notebook in `training/`).
5. Export to TFLite, and save `labels.json` in the same order as the model output.
6. Copy `plant_disease.tflite` and `labels.json` into `app/src/main/assets`.

---

## Results and honest limitations

- On the held-out **benchmark test set**, the model reaches about **95% accuracy**. The TFLite model agrees with the original Keras model on about 98% of test images.
- **Benchmark photos are easier than real fields.** Most training photos have simple backgrounds, so accuracy on real field photos, stock photos or screen photos is lower, and the model can be **overconfident**.
- The model has no "not a leaf" class yet, so it always picks the closest leaf class. The app reduces this with quality checks and the crop check, but cannot remove it.
- Some classes have few images (for example chilli leaf curl and whitefly), and their test sets are tiny, so their accuracy numbers are unreliable.
- The severity estimate uses **colour only**. Soil, background plants or a dead brown background can distort it. It works best with a single leaf on a plain background.
- Only **6 crops** are covered. Tomato and cotton were planned but no dataset was found yet.
- The Tamil text and the chemical advice have **not yet been reviewed** by a Tamil-speaking agriculture expert.

### Planned improvements

- Add a **"not a leaf"** class and real **field photos** (including photos collected through the in-app feedback) and retrain with stronger augmentation and confidence calibration.
- Expert review of the Tamil text and chemical advice.
- More crops (tomato, cotton, coconut, sugarcane, brinjal).

---

## Privacy

Everything stays on the phone. Photos, history and feedback are saved in app-private storage, and nothing is uploaded. Feedback leaves the phone only if the user taps **Share feedback data**.

---

## Datasets and credits

- **Paddy (rice) leaf diseases:** the *Paddy Doctor* paddy disease images, as shared on Kaggle by user *imbikramsaha*.
  Link: https://www.kaggle.com/datasets/imbikramsaha/paddy-doctor
  Licence: **CC0 1.0 (Public Domain)**, as stated on the Kaggle page.
  Original data: Petchiammal et al., *Paddy Doctor: A Visual Image Dataset for Automated Paddy Disease Classification and Benchmarking* ([paper](https://arxiv.org/abs/2205.11108), [project site](https://paddydoc.github.io)).
- **Banana, chilli, radish, groundnut and cauliflower leaf diseases:** *Multi-Crop Disease Dataset*, published on Mendeley Data (VIT University, Chennai Campus). It has over 23,000 field images from Chengalpattu, Kanchipuram and Krishnagiri districts, Tamil Nadu, India.
  Link: https://data.mendeley.com/datasets/6243z8r6t6/1
  Licence: **CC BY 4.0** (https://creativecommons.org/licenses/by/4.0/).
  Citation: E, Prem Kumar (2025), "Multi-Crop Disease Dataset", Mendeley Data, V1, doi: [10.17632/6243z8r6t6.1](https://doi.org/10.17632/6243z8r6t6.1)
  **Changes made:** the dataset is in YOLO object-detection format. I converted it to image classification by giving each image the label of its most frequent class, and resized images to 224x224 for training.
- **Pre-trained weights:** MobileNetV3Large (ImageNet), via Keras.

The datasets are **not** included in this repository.

---

## Author

**Divya K**, internship project, 2026.

Built with the help of Claude (Anthropic) as an AI coding assistant.

## Licence

The source code in this repository is released under the **MIT License** (see [LICENSE](LICENSE)), copyright 2026 Divya K.

The datasets are **not** part of this licence. They keep their own licences (CC0 for the paddy images and CC BY 4.0 for the multi-crop dataset), and the credits above must be kept.