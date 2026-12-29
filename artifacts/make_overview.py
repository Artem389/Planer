from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(r'E:\DART_project\Planer')
FINAL = ROOT / 'artifacts' / 'final'
FONT_DIR = ROOT / 'app' / 'src' / 'main' / 'res' / 'font'

PANELS = [
    ('tasks.png', 'Дела'),
    ('schedule.png', 'Расписание'),
    ('ideas.png', 'Идеи'),
    ('pages.png', 'Страницы'),
    ('schedule_dialog.png', 'Событие'),
    ('schedule_template.png', 'Шаблон'),
    ('notification_settings.png', 'Напоминания'),
    ('dark_theme.png', 'Тёмная тема'),
]

BG = '#F4EFE6'
INK = '#211E19'
MUTED = '#6B6458'
ACCENT = '#A94E34'

width = 1600
margin = 32
gap = 24
columns = 4
panel_w = (width - margin * 2 - gap * (columns - 1)) // columns
panel_h = round(panel_w * 2400 / 1080)
label_h = 48
row_gap = 28
header_h = 118
rows = 2
height = header_h + rows * (panel_h + label_h) + (rows - 1) * row_gap + margin

image = Image.new('RGB', (width, height), BG)
draw = ImageDraw.Draw(image)
title_font = ImageFont.truetype(str(FONT_DIR / 'lora_semibold.ttf'), 46)
subtitle_font = ImageFont.truetype(str(FONT_DIR / 'manrope_regular.ttf'), 19)
label_font = ImageFont.truetype(str(FONT_DIR / 'manrope_semibold.ttf'), 21)

draw.text((margin, 26), 'Планер', font=title_font, fill=INK)
draw.line((margin, 82, margin + 92, 82), fill=ACCENT, width=4)
draw.text((margin, 92), 'тёплый бумажный ежедневник · 20 декабря 2026', font=subtitle_font, fill=MUTED)


def rounded(image_obj, radius):
    mask = Image.new('L', image_obj.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, image_obj.width, image_obj.height), radius=radius, fill=255)
    result = Image.new('RGBA', image_obj.size)
    result.paste(image_obj.convert('RGBA'), (0, 0), mask)
    return result


for index, (filename, label) in enumerate(PANELS):
    row = index // columns
    col = index % columns
    x = margin + col * (panel_w + gap)
    y = header_h + row * (panel_h + label_h + row_gap)
    shot = Image.open(FINAL / filename).convert('RGB').resize((panel_w, panel_h), Image.LANCZOS)
    shot = rounded(shot, 26)
    image.paste(shot, (x, y), shot)
    draw.rectangle((x, y, x + panel_w - 1, y + panel_h - 1), outline='#DED3C4', width=1)
    draw.text((x + 2, y + panel_h + 10), label, font=label_font, fill=INK)

out = FINAL / 'design_overview.png'
image.save(out)
print(out, image.size)
