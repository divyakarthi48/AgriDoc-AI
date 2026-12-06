"""Convert a YOLO-format detection dataset into per-class image folders.

Usage:
    python convert_yolo_to_classes.py BASE_DIR [OUT_DIR]

BASE_DIR has data.yaml plus train/, valid/ (or val/), test/ each with images/ and labels/.
Class names must look like  <crop>_<disease>  (e.g. banana_sigatoka).
Output:  OUT_DIR/<crop>/<crop>_<disease>/<image>
Each image gets ONE class: the most frequent class in its label file
(ties broken by total box area). Images with empty labels are skipped.
"""
import ast
import re
import shutil
import sys
from collections import Counter, defaultdict
from pathlib import Path

IMG_EXT = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}


def read_names(yaml_path: Path):
    text = yaml_path.read_text()
    m = re.search(r"^names:\s*(\[.*?\])\s*$", text, re.S | re.M)
    if not m:
        raise SystemExit("Could not find a 'names: [...]' list in data.yaml")
    return ast.literal_eval(m.group(1))


def slug(s: str) -> str:
    return re.sub(r"[^a-z0-9]+", "_", s.lower()).strip("_")


def main():
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    base = Path(sys.argv[1])
    out = Path(sys.argv[2]) if len(sys.argv) > 2 else Path("raw/multicrop_converted")
    names = read_names(base / "data.yaml")

    if out.exists():
        shutil.rmtree(out)

    counts = defaultdict(int)
    skipped_empty = mixed = total = 0

    for split in ("train", "valid", "val", "test"):
        img_dir, lbl_dir = base / split / "images", base / split / "labels"
        if not img_dir.exists():
            continue
        for img in sorted(img_dir.iterdir()):
            if img.suffix.lower() not in IMG_EXT:
                continue
            total += 1
            lbl = lbl_dir / (img.stem + ".txt")
            votes, area = Counter(), Counter()
            if lbl.exists():
                for line in lbl.read_text().splitlines():
                    parts = line.split()
                    if len(parts) < 5:
                        continue
                    cid = int(float(parts[0]))
                    votes[cid] += 1
                    area[cid] += float(parts[3]) * float(parts[4])
            if not votes:
                skipped_empty += 1
                continue
            if len(votes) > 1:
                mixed += 1
            cid = max(votes, key=lambda c: (votes[c], area[c]))
            name = slug(names[cid])
            crop = name.split("_", 1)[0]
            dest = out / crop / name
            dest.mkdir(parents=True, exist_ok=True)
            shutil.copy2(img, dest / f"{split}_{img.name}")
            counts[name] += 1

    print(f"Images seen: {total}, skipped (no label): {skipped_empty}, "
          f"multi-class images: {mixed}")
    print("\nImages per class:")
    for name in sorted(counts):
        print(f"  {name:45s} {counts[name]}")
    print(f"\nWritten to: {out.resolve()}")


if __name__ == "__main__":
    main()
