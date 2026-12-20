"""Генерація ілюстрацій продуктів через локальний ComfyUI (FLUX.1-schnell).

Запуск: python tools/gen_art.py [вихідна_тека]
ComfyUI має працювати на 127.0.0.1:8188 (D:\\ComfyUI).
"""
import json, sys, time, urllib.request, uuid, os

HOST = "http://127.0.0.1:8188"
OUT = sys.argv[1] if len(sys.argv) > 1 else "art_test"

STYLE = ("cute anime style food illustration, cel shading, clean bold lineart, "
         "glossy soft highlights, vibrant cheerful colors, single object centered, "
         "plain warm cream background, sticker-like, no text, no face, no characters, "
         "high detail, appetizing")

ITEMS = {
    "milk": "a glass of fresh white milk next to a small milk carton",
    "fig": "two fresh purple figs, one cut in half showing pink seedy flesh",
    "banana": "one whole unpeeled ripe yellow banana lying on its side, smooth curved peel, brown stem tip, simple and anatomically correct",
    "borscht": "Ukrainian borscht in a white ceramic bowl seen from a 45 degree angle, deep ruby red clear beet soup broth with visible strips of beetroot, cabbage and potato cubes, one spoon of white sour cream on top, a sprig of dill, a slice of dark rye bread beside the bowl",
    "cheese": "a wedge of yellow hard cheese with small holes",
    "oatmeal": "a bowl of oatmeal porridge topped with banana slices and berries",
    "apple": "a shiny red apple with a green leaf",
    "salmon": "one whole raw salmon steak fillet, bright orange-pink flesh with clear white fat stripes, silver skin on the bottom, lying on a small wooden board, lemon wedge beside it, clearly recognizable salmon",
}


def workflow(prompt: str, seed: int, prefix: str) -> dict:
    return {
        "1": {"class_type": "CheckpointLoaderSimple", "inputs": {"ckpt_name": "flux1-schnell-fp8.safetensors"}},
        "2": {"class_type": "CLIPTextEncode", "inputs": {"text": prompt, "clip": ["1", 1]}},
        "3": {"class_type": "CLIPTextEncode", "inputs": {"text": "", "clip": ["1", 1]}},
        "4": {"class_type": "EmptySD3LatentImage", "inputs": {"width": 1024, "height": 1024, "batch_size": 1}},
        "5": {"class_type": "KSampler", "inputs": {
            "model": ["1", 0], "positive": ["2", 0], "negative": ["3", 0], "latent_image": ["4", 0],
            "seed": seed, "steps": 4, "cfg": 1.0, "sampler_name": "euler", "scheduler": "simple", "denoise": 1.0}},
        "6": {"class_type": "VAEDecode", "inputs": {"samples": ["5", 0], "vae": ["1", 2]}},
        "7": {"class_type": "SaveImage", "inputs": {"images": ["6", 0], "filename_prefix": prefix}},
    }


def post(path, data):
    req = urllib.request.Request(HOST + path, json.dumps(data).encode(), {"Content-Type": "application/json"})
    return json.loads(urllib.request.urlopen(req).read())


def get(path):
    return json.loads(urllib.request.urlopen(HOST + path).read())


def main():
    os.makedirs(OUT, exist_ok=True)
    cid = str(uuid.uuid4())
    only = os.environ.get("ONLY", "").split(",") if os.environ.get("ONLY") else list(ITEMS)
    seeds = int(os.environ.get("SEEDS", "1"))
    jobs = [(k, n) for k in only for n in range(seeds)]
    for key, n in jobs:
        desc = ITEMS[key]
        name = key if seeds == 1 else f"{key}_{n}"
        r = post("/prompt", {"prompt": workflow(f"{desc}, {STYLE}", 1000 + n * 77, f"cal_{name}"), "client_id": cid})
        pid = r["prompt_id"]
        while True:
            h = get(f"/history/{pid}")
            if pid in h:
                break
            time.sleep(1)
        for node in h[pid]["outputs"].values():
            for img in node.get("images", []):
                q = f"/view?filename={img['filename']}&subfolder={img['subfolder']}&type={img['type']}"
                data = urllib.request.urlopen(HOST + q).read()
                with open(os.path.join(OUT, f"{name}.png"), "wb") as f:
                    f.write(data)
        print("ok", name, flush=True)


if __name__ == "__main__":
    main()
