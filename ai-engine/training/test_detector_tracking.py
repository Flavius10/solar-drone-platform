import os, sys, tempfile, unittest
import cv2
import numpy as np
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "src"))
from detector_tracking import IouTracker, greedy_match, iou_matrix, run_tracking_with_detector


class TrackerTests(unittest.TestCase):
    def test_iou(self):
        m = iou_matrix([(0, 0, 10, 10)], [(0, 0, 10, 10), (20, 20, 30, 30), (5, 0, 15, 10)])
        self.assertAlmostEqual(m[0][0], 1.0)
        self.assertEqual(m[0][1], 0.0)
        self.assertAlmostEqual(m[0][2], 1 / 3, places=5)

    def test_greedy_one_to_one(self):
        pairs, rows, cols = greedy_match(np.array([[0.9, 0.8], [0.7, 0.1]]), 0.3)
        self.assertEqual(sorted(pairs), [(0, 0)])  # row1 only overlaps col0 which is taken
        self.assertEqual(rows, [1]); self.assertEqual(cols, [1])

    def test_same_id_for_moving_object_and_new_id_for_second(self):
        t = IouTracker()
        ids = []
        for step in range(6):
            x = 10 + step * 6
            out = t.update([((x, 10, x + 40, 50), 0.9)])
            ids.append(out[0][0])
        self.assertEqual(len(set(ids)), 1)
        out = t.update([((10 + 36, 10, 10 + 76, 50), 0.9), ((300, 300, 340, 340), 0.9)])
        self.assertEqual(len({i for i, _ in out}), 2)

    def test_low_confidence_keeps_track_but_cannot_start_one(self):
        t = IouTracker()
        a = t.update([((10, 10, 50, 50), 0.9)])[0][0]
        b = t.update([((12, 10, 52, 50), 0.2)])
        self.assertEqual(b[0][0], a)
        self.assertEqual(t.update([((400, 400, 440, 440), 0.2)]), [])

    def test_camera_shift_compensation(self):
        t = IouTracker()
        a = t.update([((10, 10, 50, 50), 0.9)])[0][0]
        # the scene jumps 60 px to the right: without compensation IoU would be 0
        b = t.update([((70, 10, 110, 50), 0.9)], camera_shift=(60, 0))
        self.assertEqual(b[0][0], a)

    def test_lost_track_expires(self):
        t = IouTracker(max_missed=2)
        t.update([((10, 10, 50, 50), 0.9)])
        for _ in range(4):
            t.update([])
        self.assertEqual(t.tracks, [])


class VideoTests(unittest.TestCase):
    def test_counts_two_objects_once_each(self):
        path = os.path.join(tempfile.mkdtemp(), "v.avi")
        w = cv2.VideoWriter(path, cv2.VideoWriter_fourcc(*"MJPG"), 10, (320, 240))
        for i in range(20):
            frame = np.full((240, 320, 3), 90, np.uint8)
            cv2.rectangle(frame, (20 + i * 3, 40), (60 + i * 3, 80), (255, 255, 255), -1)
            cv2.rectangle(frame, (200, 150), (240, 190), (0, 0, 255), -1)
            w.write(frame)
        w.release()

        def detect(rgb):
            out = []
            ys, xs = np.where((rgb[..., 0] > 200) & (rgb[..., 1] > 200) & (rgb[..., 2] > 200))
            if len(xs): out.append((1, 0.8, (xs.min(), ys.min(), xs.max(), ys.max())))
            ys, xs = np.where((rgb[..., 0] > 200) & (rgb[..., 1] < 50))
            if len(xs): out.append((2, 0.7, (xs.min(), ys.min(), xs.max(), ys.max())))
            return out

        res = run_tracking_with_detector(detect, {1: "CRACK", 2: "HOTSPOT"}, set(), path, 3, 1)
        self.assertEqual(sorted(t["label"] for t in res["tracks"]), ["CRACK", "HOTSPOT"])
        self.assertEqual(res["framesAnalyzed"], 20)
        self.assertTrue(all(t["framesSeen"] >= 15 for t in res["tracks"]))
        self.assertTrue(res["tracks"][0]["frameJpegBase64"])


if __name__ == "__main__":
    unittest.main()
