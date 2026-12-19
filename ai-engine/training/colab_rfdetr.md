# RF-DETR on Google Colab (free GPU)

1. Zip `ai-engine/datasets/merged_defect` (YOLO format) and the YOLO `best.pt`; upload to Colab (Runtime > Change runtime type > GPU).
2. Cells:

```python
!git clone <your repo url> repo   # or upload ai-engine/training manually
%cd repo/ai-engine/training
!pip install -r requirements-train.txt rfdetr
!unzip -q /content/merged_defect.zip -d ../datasets/
!python train_rfdetr.py --profile defect --size base --epochs 50
!python compare_models.py --profile defect --yolo /content/best.pt --rfdetr $(find .. -name "checkpoint_best*.pth" | head -1) | tee rfdetr_vs_yolo.txt
```

3. Download `rfdetr_vs_yolo.txt` and the `.pth`; put the table in the thesis. If RF-DETR is not clearly better, say so: the comparison itself is the result.
