import argparse
import os
import sys
from pathlib import Path

import yaml

HERE = Path(__file__).parent
RAW = HERE.parent / "datasets" / "raw"


def pick_version(project, fallback):
    try:
        versions = project.versions()
        numbers = []
        for v in versions:
            raw = getattr(v, "version", None)
            try:
                numbers.append(int(raw))
            except (TypeError, ValueError):
                continue
        if numbers:
            return max(numbers)
    except Exception:
        pass
    return fallback


def main():
    parser = argparse.ArgumentParser(description="Descarca seturile Roboflow din sources.yaml in datasets/raw/<nume>.")
    parser.add_argument("--only", nargs="*", help="Descarca doar aceste nume din sources.yaml")
    parser.add_argument("--pinned", action="store_true", help="Foloseste versiunea din sources.yaml, nu cea mai noua")
    args = parser.parse_args()

    api_key = os.environ.get("ROBOFLOW_API_KEY")
    if not api_key:
        print("Seteaza variabila ROBOFLOW_API_KEY (cheia ta din Roboflow, Settings > API Keys).")
        sys.exit(1)

    from roboflow import Roboflow

    rf = Roboflow(api_key=api_key)
    sources = yaml.safe_load((HERE / "sources.yaml").read_text())["roboflow"]
    RAW.mkdir(parents=True, exist_ok=True)

    failed = []
    for source in sources:
        name = source["name"]
        if args.only and name not in args.only:
            continue
        target = RAW / name
        if (target / "data.yaml").exists():
            print(f"[skip] {name} exista deja")
            continue
        try:
            project = rf.workspace(source["workspace"]).project(source["project"])
            version = source["version"] if args.pinned else pick_version(project, source["version"])
            print(f"[download] {name} ({source['workspace']}/{source['project']} v{version})")
            project.version(version).download("yolov11", location=str(target))
        except Exception as error:
            print(f"[esuat] {name}: {error}")
            failed.append(name)

    if failed:
        print("\nNu s-au descarcat: " + ", ".join(failed))
        print("Descarca-le manual de pe Roboflow (format YOLOv11) si pune-le in datasets/raw/<nume>/ (cu data.yaml si folderele train/valid/test).")
        sys.exit(2)
    print("\nGata. Urmeaza: python merge_datasets.py --profile defect")


if __name__ == "__main__":
    main()
