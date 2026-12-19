"""Turn the CSV from evaluate_tracking.py into a short PDF report (table + chart + conclusion).

Usage:  python src\\summarize_tracking.py tracking_synth.csv [--out raport_tracking.pdf]
Needs:  pip install reportlab matplotlib
"""
import argparse, csv, io, os
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4, landscape
from reportlab.lib.styles import getSampleStyleSheet
from reportlab.lib.units import cm
from reportlab.platypus import Image, Paragraph, SimpleDocTemplate, Spacer, Table, TableStyle


def num(v):
    try:
        return float(v)
    except (TypeError, ValueError):
        return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("csv")
    ap.add_argument("--out", default=None)
    a = ap.parse_args()
    with open(a.csv, encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    out = a.out or os.path.splitext(a.csv)[0] + "_raport.pdf"
    scored = [r for r in rows if num(r["rel_error_pct"]) is not None]
    scored.sort(key=lambda r: (num(r["abs_error"]), num(r["seconds"])))
    best = scored[0] if scored else None
    truth = int(num(rows[0]["truth_total"]) or 0)

    # chart: counted vs truth per configuration
    labels = [f"{r['tracker']}\ns{r['vid_stride']}/m{r['min_frames']}" for r in rows]
    counted = [int(r["tracked_unique"]) for r in rows]
    naive = [int(r["raw_detections"]) for r in rows]
    fig, ax = plt.subplots(figsize=(9, 3.6))
    ax.bar(range(len(rows)), counted, color="#e6007a", label="Counted with tracking")
    if truth:
        ax.axhline(truth, color="#222", ls="--", label=f"Ground truth ({truth})")
    ax.set_xticks(range(len(rows))); ax.set_xticklabels(labels, fontsize=7)
    ax.set_ylabel("Unique defects"); ax.legend(fontsize=8); fig.tight_layout()
    buf = io.BytesIO(); fig.savefig(buf, format="png", dpi=160); buf.seek(0)

    st = getSampleStyleSheet()
    doc = SimpleDocTemplate(out, pagesize=landscape(A4), leftMargin=1.5 * cm, rightMargin=1.5 * cm, topMargin=1.3 * cm, bottomMargin=1.3 * cm)
    parts = [Paragraph("Defect counting evaluation (tracking)", st["Title"])]
    video = rows[0]["video"] if rows else "-"
    parts.append(Paragraph(f"Video: {video} &nbsp;|&nbsp; Ground truth: {truth} defects &nbsp;|&nbsp; Configurations tested: {len(rows)}", st["Normal"]))
    parts.append(Spacer(1, 8))
    if best:
        naive_err = num(best["naive_error_pct"])
        parts.append(Paragraph(
            f"<b>Conclusion.</b> Best configuration: tracker <b>{best['tracker']}</b>, stride {best['vid_stride']}, min_frames {best['min_frames']}: "
            f"counted <b>{best['tracked_unique']}</b> vs {truth} real (error {best['rel_error_pct']}%). "
            f"Counting raw detections without tracking would give {best['raw_detections']} (error {naive_err}%). "
            f"Tracking removes duplicate counts of the same defect across frames.", st["Normal"]))
        parts.append(Spacer(1, 8))
    parts.append(Image(buf, width=22 * cm, height=8.8 * cm))
    parts.append(Spacer(1, 8))
    head = ["Tracker", "Stride", "Min frames", "Raw detections", "Counted", "Truth", "Abs err", "Err %", "Naive err %", "Sec"]
    data = [head] + [[r["tracker"], r["vid_stride"], r["min_frames"], r["raw_detections"], r["tracked_unique"], r["truth_total"],
                      r["abs_error"], r["rel_error_pct"], r["naive_error_pct"], r["seconds"]] for r in rows]
    t = Table(data, repeatRows=1)
    t.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, 0), colors.HexColor("#e6007a")), ("TEXTCOLOR", (0, 0), (-1, 0), colors.white),
                           ("FONTSIZE", (0, 0), (-1, -1), 8), ("GRID", (0, 0), (-1, -1), 0.3, colors.grey),
                           ("ROWBACKGROUNDS", (0, 1), (-1, -1), [colors.white, colors.HexColor("#f4f4f6")])]))
    parts.append(t)
    doc.build(parts)
    print("Saved:", out)


if __name__ == "__main__":
    main()
