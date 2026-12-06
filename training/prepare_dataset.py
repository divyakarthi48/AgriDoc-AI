"""Merge several leaf-disease datasets into one train/val/test dataset.

Edit SOURCES below, then run:  python prepare_dataset.py

Each source folder must look like:
    <source>/<disease_class_name>/<images...>
Output (copies, originals untouched):
    dataset/train|val|test/<crop>__<disease>/<images...>
"""
import hashlib
import random
import re
import shutil
from collections import defaultdict
from pathlib import Path

# ---- EDIT THIS: crop name -> list of source folders (class subfolders inside) ----
SOURCES = {
    # paddy: put YOUR printed path to the Kaggle train_images folder here
    "paddy":       ["/root/.cache/kagglehub/REPLACE_WITH_YOUR_PATH/train_images"],
    "banana":      ["raw/multicrop_converted/banana"],
    "cauliflower": ["raw/multicrop_converted/cauliflower"],
    "chilli":      ["raw/multicrop_converted/chilli"],
    "groundnut":   ["raw/multicrop_converted/groundnut"],
    "radish":      ["raw/multicrop_converted/radish"],
    # not downloaded yet (missing folders only print a warning):
    "tomato":      ["raw/plantvillage_tomato"],
    "cotton":      ["raw/cotton_leaf"],
}
OUT_DIR = Path("dataset")
SPLIT = (0.70, 0.15, 0.15)   # train, val, test
MIN_IMAGES = 60              # skip classes smaller than this (after dedupe)
MAX_PER_CLASS = 1500         # cap huge classes to reduce imbalance (None = no cap)
RENAME = {"normal": "healthy"}   # unify label names across datasets
EXCLUDE = {                  # classes to leave out (not leaf symptoms)
    "paddy__dead_heart",
    "paddy__bacterial_panicle_blight",
}
SEED = 42
IMG_EXT = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}


def clean(name: str) -> str:
    name = name.lower().strip()
    name = re.sub(r"^[a-z]+_{2,3}", "", name) if name.startswith("tomato___") else name
    name = re.sub(r"[^a-z0-9]+", "_", name).strip("_")
    return name or "unknown"


def file_hash(path: Path) -> str:
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    random.seed(SEED)
    classes = defaultdict(list)   # "crop__disease" -> [paths]
    seen = set()
    dupes = 0

    for crop, folders in SOURCES.items():
        for folder in folders:
            root = Path(folder)
            if not root.exists():
                print(f"[warn] missing folder: {root}")
                continue
            for class_dir in sorted(p for p in root.iterdir() if p.is_dir()):
                disease = clean(class_dir.name)
                if disease.startswith(crop + "_"):
                    disease = disease[len(crop) + 1:]
                disease = RENAME.get(disease, disease)
                label = f"{crop}__{disease}"
                if label in EXCLUDE:
                    continue
                for img in class_dir.rglob("*"):
                    if img.suffix.lower() not in IMG_EXT:
                        continue
                    digest = file_hash(img)
                    if digest in seen:
                        dupes += 1
                        continue
                    seen.add(digest)
                    classes[label].append(img)

    if OUT_DIR.exists():
        shutil.rmtree(OUT_DIR)

    kept, skipped = [], []
    for label, imgs in sorted(classes.items()):
        if len(imgs) < MIN_IMAGES:
            skipped.append((label, len(imgs)))
            continue
        random.shuffle(imgs)
        if MAX_PER_CLASS:
            imgs = imgs[:MAX_PER_CLASS]
        n = len(imgs)
        n_train = int(n * SPLIT[0])
        n_val = int(n * SPLIT[1])
        parts = {
            "train": imgs[:n_train],
            "val": imgs[n_train:n_train + n_val],
            "test": imgs[n_train + n_val:],
        }
        for split, items in parts.items():
            dest = OUT_DIR / split / label
            dest.mkdir(parents=True, exist_ok=True)
            for i, src in enumerate(items):
                shutil.copy2(src, dest / f"{i:05d}{src.suffix.lower()}")
        kept.append((label, n))

    print(f"\nDuplicates removed: {dupes}")
    print(f"\nClasses kept ({len(kept)}):")
    for label, n in kept:
        print(f"  {label:50s} {n}")
    if skipped:
        print(f"\nSkipped (< {MIN_IMAGES} images):")
        for label, n in skipped:
            print(f"  {label:50s} {n}")
    print(f"\nOutput written to: {OUT_DIR.resolve()}")


if __name__ == "__main__":
    main()
