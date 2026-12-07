# AgriDoc AI

An **offline Android app** that identifies likely diseases from a photo of a crop leaf, estimates how severe the damage is, and gives basic treatment advice in **English and Tamil**.

Built as an internship project: *Plant Disease Detection System, an image classification application that identifies possible plant diseases from leaf images using machine learning / deep learning.*

> **Important:** AgriDoc AI gives an AI suggestion, not a confirmed diagnosis. For serious crop problems, consult your local agriculture officer. Chemical names in the app are general information only. Follow the product label and expert advice.

---

## Screenshots

<img src="screenshots/Home.jpeg" width="250"> <img src="screenshots/Result.jpeg" width="250"> <img src="screenshots/History.jpeg" width="250">

*Home, Result and History screens.*

---

## Features

| Feature | What it does |
|---|---|
| **Fully offline** | The model runs on the phone. No internet, server or account is needed. |
| **English and Tamil** | The whole app, including disease names and care tips, switches between the two languages. |
| **Leaf classification** | Identifies **38 classes** across **6 crops** (diseases, pests, viruses, nutrient problems, and healthy leaves). |
| **"Not a leaf" detection** | The model has its own "not a leaf" class, so photos of screens, faces, objects and so on get **"This does not look like a leaf of a supported crop"** instead of a made-up disease. |
| **Confidence score** | Shows High / Medium confidence with a percentage, calibrated on held-out data. Below a threshold the app says **"Not sure, please retake the photo"** instead of guessing. |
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
2. The photo is shrunk to 224x224 in smooth halving steps (a single rough step loses thin details like small leaf spots). **Quality check** (plain pixel maths): sharpness (Laplacian variance), brightness, and how much of the photo is leaf-coloured / green.
3. **Classifier:** a MobileNetV3Large model (TensorFlow Lite) gives probabilities for 39 outputs: the 38 crop classes plus one **"not a leaf"** class. The probabilities are then calibrated with a temperature of 1.35.
4. **Not a leaf?** If the model puts 50% or more of its belief on "not a leaf", the app says so and shows no disease.
5. **Crop filter:** probabilities are restricted to the selected crop and re-normalised. The app also checks how much of the model's belief is on the selected crop, which is how wrong-crop photos are caught ("Check as Paddy").
6. **Decision:** if confidence is below 0.7, or the model puts too little belief on the selected crop, the app answers "Not sure".
7. **Severity:** the share of leaf pixels with a diseased colour (yellow, brown, rust, dark spots) compared with healthy green.
8. **Advice** is read from `advice.json` in the app's assets (English and Tamil).

---

## Tech stack

| Part | Technology |
|---|---|
| Model training | Python, TensorFlow / Keras, Google Colab (T4 GPU) |
| Model | MobileNetV3Large, transfer learning, two-stage fine-tuning, class weights, strong data augmentation, temperature calibration |
| Model format | TensorFlow Lite (about 3.3 MB, 224x224 RGB input, 39 outputs) |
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
│   └── AgriDoc_train_v3.ipynb           # Colab notebook: train, evaluate, calibrate, export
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
4. Add a `none__not_a_leaf` folder to each split (70/15/15). I used 700 photos from Imagenette and 800 from Caltech-101 (leaving out plant-like classes), resized to 224x224.
5. Train MobileNetV3Large in Colab with `training/AgriDoc_train_v3.ipynb` (it also covers step 4, steps 6 and 7 below). Stage 1 trains only the new top layer (5 epochs, learning rate 1e-3). Stage 2 fine-tunes the whole network (up to 15 epochs, learning rate 5e-5, early stopping), with square-root class weights and **mild** augmentation (horizontal flip, small rotation, small zoom, small contrast and brightness changes). My first retrain used much stronger augmentation (big zoom, shifts, large rotation, vertical flips). It scored the same on the benchmark but got a real blast photo wrong, so I went back to mild augmentation.
6. Pick the temperature that minimises the validation loss (1.35 here). The app applies it when reading the model output.
7. Export to TFLite, and save `labels.json` in the same order as the model output (alphabetical, 39 entries).
8. Copy `plant_disease.tflite` and `labels.json` into `app/src/main/assets`.

---

## Results and honest limitations

Measured on a held-out test set of 4,412 images that the model never saw during training:

| Measure | Result |
|---|---|
| Overall accuracy (39 classes) | **96.3%** |
| "Not a leaf" photos caught | **99.6%** (225 images) |
| Real leaves wrongly called "not a leaf" | 1 of 4,187 |
| Accuracy of answers the app actually gives (confidence 0.7 or more, after calibration) | **98.5%**, and the app answers on 93.9% of photos |
| TFLite vs Keras model, same prediction | 299 of 300 images (99.7%) |

**Known limits**

- **Benchmark photos are easier than real fields.** Most photos have simple backgrounds, so accuracy on real field photos, stock photos or screen photos is lower, and the model can still be overconfident. The numbers above are not field accuracy. On busy photos with several leaves and a cluttered background, the app may answer "Not sure" instead of guessing. A real field photo of rice blast (several leaves, panicles, busy background) is identified correctly as Blast, 88%.
- **How a photo is shrunk matters a lot.** Camera photos are large, and shrinking them to 224x224 in one rough step gave a different (wrong) answer for the same photo. The app now shrinks photos in smooth halving steps before the final size. I found this by comparing the model's answers on the same photo with different resizing methods.
- Some classes are weak. **Chilli leaf curl** (recall 0.17, 12 test images) and **chilli whitefly** (0.57, 14 images) have too few images, so their numbers are unreliable and the app may miss them. Paddy blast is 0.89; paddy hispa, paddy downy mildew and banana Sigatoka are 0.93 to 0.95.
- The "not a leaf" class was trained on everyday object photos. A leaf of a plant outside the 6 crops (a weed or a garden plant) can still be mistaken for a supported crop.
- The severity estimate uses **colour only**. Soil, background plants or a dead brown background can distort it. It works best with a single leaf on a plain background.
- Only **6 crops** are covered. Tomato and cotton were planned but no dataset was found yet.
- The Tamil text and the chemical advice have **not yet been reviewed** by a Tamil-speaking agriculture expert.

### Planned improvements

- Collect real **field photos** (including photos gathered through the in-app feedback) to test and retrain the model, and add more images for the weak classes above.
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
- **"Not a leaf" examples:** 700 photos from **Imagenette** (fast.ai, a small subset of ImageNet, https://github.com/fastai/imagenette) and 800 photos from **Caltech-101** (L. Fei-Fei, R. Fergus, P. Perona, 2004, doi: [10.22002/D1.20086](https://doi.org/10.22002/D1.20086)), both loaded through TensorFlow Datasets. They were used only to train the "not a leaf" class. See each dataset's page for its licence.
- **Pre-trained weights:** MobileNetV3Large (ImageNet), via Keras.

The datasets are **not** included in this repository.

---

## Author

**Divya K**, internship project, 2026.

Built with the help of Claude (Anthropic) as an AI coding assistant.

## Licence

The source code in this repository is released under the **MIT License** (see [LICENSE](LICENSE)), copyright 2026 Divya K.

The datasets are **not** part of this licence. They keep their own licences (CC0 for the paddy images and CC BY 4.0 for the multi-crop dataset), and the credits above must be kept.
