"""Prints small copies of the test's pictures in the log, as text."""
import base64, glob, io
from PIL import Image

for f in sorted(glob.glob("pictures/*.png")):
    im = Image.open(f).convert("RGB")
    im.thumbnail((420, 900))
    b = io.BytesIO()
    im.save(b, "JPEG", quality=72)
    t = base64.b64encode(b.getvalue()).decode()
    print("PICTURE", f)
    for i in range(0, len(t), 4000):
        print("PART", t[i:i + 4000])
