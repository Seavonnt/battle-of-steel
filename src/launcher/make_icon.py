from PIL import Image, ImageDraw, ImageFilter
import os, math

S = 1024
img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
# rounded square background
def rr(box, r, fill):
    d.rounded_rectangle(box, radius=r, fill=fill)
rr((16, 16, S-16, S-16), 210, (8, 12, 18, 255))
# vertical gradient overlay via mask
grad = Image.new("RGBA", (S, S), (0, 0, 0, 0))
gd = ImageDraw.Draw(grad)
for y in range(16, S-16):
    t = (y - 16) / (S - 32)
    c = (int(18 + 14*(1-t)), int(30 + 22*(1-t)), int(42 + 30*(1-t)), 255)
    gd.line([(16, y), (S-16, y)], fill=c)
mask = Image.new("L", (S, S), 0)
ImageDraw.Draw(mask).rounded_rectangle((16, 16, S-16, S-16), radius=210, fill=255)
img.paste(grad, (0, 0), mask)
d = ImageDraw.Draw(img)
# glow behind
glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
gd = ImageDraw.Draw(glow)
for r in range(420, 0, -6):
    a = int(70 * (1 - r/420) ** 2)
    gd.ellipse((S/2-r, S/2-r*0.8, S/2+r, S/2+r*0.8), fill=(201, 162, 39, a))
glow = glow.filter(ImageFilter.GaussianBlur(24))
img.alpha_composite(glow)
d = ImageDraw.Draw(img)
# radar rings
for r in (390, 320, 250):
    d.ellipse((S/2-r, S/2-r*0.72, S/2+r, S/2+r*0.72), outline=(201, 162, 39, 60), width=5)
# gold border
d.rounded_rectangle((28, 28, S-28, S-28), radius=200, outline=(255, 211, 122, 255), width=10)
d.rounded_rectangle((46, 46, S-46, S-46), radius=186, outline=(201, 162, 39, 150), width=4)
# tank silhouette (side view, facing right)
gold = (255, 211, 122, 255)
gold2 = (201, 162, 39, 255)
dark = (12, 16, 20, 255)
# ground glow
d.ellipse((190, 720, 840, 830), fill=(201, 162, 39, 70))
# tracks
d.rounded_rectangle((170, 630, 860, 760), radius=64, fill=gold2)
d.rounded_rectangle((176, 624, 854, 742), radius=58, fill=gold)
d.rounded_rectangle((210, 660, 820, 724), radius=32, fill=dark)
for i in range(7):
    cx = 250 + i * 84
    d.ellipse((cx-30, 668, cx+30, 728), fill=gold2)
    d.ellipse((cx-13, 685, cx+13, 711), fill=(60, 46, 16, 255))
# hull
d.polygon([(150, 640), (870, 640), (830, 540), (195, 540)], fill=gold)
d.polygon([(200, 545), (830, 545), (790, 470), (240, 470)], fill=(255, 230, 170, 255))
# ERA blocks
for i in range(7):
    x = 250 + i * 80
    d.rounded_rectangle((x, 560, x+54, 608), radius=8, fill=(201, 162, 39, 255))
# turret
d.rounded_rectangle((300, 360, 650, 500), radius=74, fill=gold)
d.rounded_rectangle((330, 340, 550, 420), radius=42, fill=(255, 230, 170, 255))
# cupola
d.rounded_rectangle((430, 275, 530, 350), radius=32, fill=gold2)
d.rectangle((466, 240, 486, 290), fill=gold)
d.ellipse((455, 220, 500, 260), fill=(255, 240, 200, 255))
# barrel
d.rounded_rectangle((630, 395, 960, 440), radius=20, fill=gold)
for x in (690, 770, 850):
    d.rounded_rectangle((x, 380, x+22, 455), radius=8, fill=gold2)
d.rounded_rectangle((930, 375, 1010, 462), radius=18, fill=gold2)
d.rectangle((975, 390, 1012, 448), fill=dark)
# antenna
d.line([(360, 360), (330, 180)], fill=gold, width=12)
d.ellipse((314, 158, 350, 194), fill=(255, 240, 200, 255))
# spotlight
d.ellipse((180, 560, 250, 620), fill=(255, 248, 220, 255))
# star top-left badge
star = []
cx, cy, R, r = 770, 250, 80, 34
for i in range(10):
    ang = -math.pi/2 + i * math.pi/5
    rad = R if i % 2 == 0 else r
    star.append((cx + math.cos(ang)*rad, cy + math.sin(ang)*rad))
d.polygon(star, fill=(255, 240, 200, 255), outline=(201, 162, 39, 255))
# subtle scanline
for y in range(16, S-16, 6):
    d.line([(16, y), (S-16, y)], fill=(255, 255, 255, 6))
# re-mask rounded corners
mask2 = Image.new("L", (S, S), 0)
ImageDraw.Draw(mask2).rounded_rectangle((16, 16, S-16, S-16), radius=210, fill=255)
out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
out.paste(img, (0, 0), mask2)
os.makedirs("build/AppIcon.iconset", exist_ok=True)
for sz in (16, 32, 128, 256, 512):
    out.resize((sz, sz), Image.LANCZOS).save(f"build/AppIcon.iconset/icon_{sz}x{sz}.png")
    out.resize((sz*2, sz*2), Image.LANCZOS).save(f"build/AppIcon.iconset/icon_{sz}x{sz}@2x.png")
print("iconset ready")
