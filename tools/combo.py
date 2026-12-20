import sys
from PIL import Image
out_name, files = sys.argv[1], sys.argv[2:]
ims = [Image.open(f).convert("RGB") for f in files]
ims = [i.resize((i.width // 2, i.height // 2)) for i in ims]
out = Image.new("RGB", (sum(i.width for i in ims) + 10 * (len(ims) - 1), ims[0].height), "black")
x = 0
for i in ims:
    out.paste(i, (x, 0)); x += i.width + 10
out.save(out_name)
