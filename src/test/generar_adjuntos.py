from pathlib import Path
from reportlab.pdfgen import canvas
from reportlab.lib.colors import HexColor
from PIL import Image, ImageDraw, ImageFont
import subprocess
import os

out = Path('output/pdf/adjuntos-prueba')
out.mkdir(parents=True, exist_ok=True)
for name, title in [('01-identidad.pdf', 'DOCUMENTO DE IDENTIDAD'),
                    ('02-licencia.pdf', 'LICENCIA DE CONDUCIR'),
                    ('03-soat.pdf', 'SOAT'),
                    ('04-tarjeta-propiedad.pdf', 'TARJETA DE PROPIEDAD')]:
    path = out / name
    c = canvas.Canvas(str(path), pagesize=(595, 842))
    c.setFillColor(HexColor('#008577'))
    c.rect(0, 710, 595, 132, fill=1, stroke=0)
    c.setFillColor(HexColor('#FFFFFF'))
    c.setFont('Helvetica-Bold', 20)
    c.drawString(40, 775, 'IoTelito - archivo de prueba')
    c.setFillColor(HexColor('#152536'))
    c.setFont('Helvetica-Bold', 19)
    c.drawString(40, 655, title)
    c.setFont('Helvetica', 13)
    for y, line in zip(range(600, 380, -32), [
        'DOCUMENTO FICTICIO - SIN VALIDEZ',
        'Uso exclusivo: pruebas de carga de archivos.',
        'No representa un documento oficial.',
        'No contiene datos personales reales.',
        'Permite verificar subida, consulta y rechazo/aprobacion.',
    ]):
        c.drawString(40, y, line)
    c.save()
    subprocess.run([
        os.environ.get('PDFTOPPM', 'pdftoppm'),
        '-scale-to', '900', '-png', '-singlefile', str(path), str(out / name)
    ], check=True)

try:
    font = ImageFont.truetype('DejaVuSans-Bold.ttf', 30)
    small = ImageFont.truetype('DejaVuSans.ttf', 23)
except OSError:
    font = ImageFont.load_default(size=30)
    small = ImageFont.load_default(size=23)
for name, title in [('05-foto-conductor.jpg', 'FOTO CONDUCTOR'), ('06-foto-vehiculo.jpg', 'FOTO VEHICULO')]:
    image = Image.new('RGB', (900, 600), '#eef7f5')
    draw = ImageDraw.Draw(image)
    draw.rectangle((35, 35, 865, 565), outline='#008577', width=5)
    draw.text((70, 95), title, font=font, fill='#12352f')
    draw.text((70, 210), 'IMAGEN FICTICIA - SIN VALIDEZ', font=font, fill='#12352f')
    draw.text((70, 290), 'Solo para probar la subida de archivos en IoTelito.', font=small, fill='#12352f')
    draw.text((70, 350), 'No contiene personas ni documentos reales.', font=small, fill='#12352f')
    image.save(out / name, quality=90)
print(out.resolve())
