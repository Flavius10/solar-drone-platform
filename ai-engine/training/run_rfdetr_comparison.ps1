# One-shot: train RF-DETR on the merged defect dataset, then compare it with your YOLO model.
# Run from ai-engine/training in PowerShell:   .\run_rfdetr_comparison.ps1
# Needs an NVIDIA GPU (or use colab_rfdetr.md). Result table is saved to rfdetr_vs_yolo.txt
param(
  [string]$Profile = "defect",
  [string]$Size = "base",
  [int]$Epochs = 50,
  [string]$Yolo = "..\..\models\defect_detection\solar_defect_v1\weights\best.pt"
)
$ErrorActionPreference = "Stop"
python -m pip install -r requirements-train.txt rfdetr
python train_rfdetr.py --profile $Profile --size $Size --epochs $Epochs
$ckpt = Get-ChildItem -Recurse -Filter "checkpoint_best*.pth" .. | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $ckpt) { throw "No RF-DETR checkpoint found after training" }
python compare_models.py --profile $Profile --yolo $Yolo --rfdetr $ckpt.FullName --size $Size | Tee-Object -FilePath rfdetr_vs_yolo.txt
Write-Host "Done. Table in rfdetr_vs_yolo.txt. To serve it: set DEFECT_BACKEND=rfdetr and DEFECT_MODEL_PATH=$($ckpt.FullName)"
