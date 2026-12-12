from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

for weight in [550, 790]:
    font = TTFont("../store-listing/fonts/GoogleSansFlex-Latin.woff2")
    instantiateVariableFont(
        font, dict(opsz=72, wdth=100, wght=weight, ROND=55, slnt=0), inplace=True
    )
    font.flavor = None
    font.save(f"build/{weight}.ttf")
