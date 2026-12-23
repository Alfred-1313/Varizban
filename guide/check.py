import pymupdf as pdf
doc=pdf.open("artifacts/Varizban-Guide-FA.pdf")
assert len(doc)==14
assert {l.get('page') for l in doc[0].get_links()}==set(range(len(doc)))
print(len(doc),'pages',sum(len(p.get_links()) for p in doc),'links')
for number,p in enumerate(doc):
    text=p.get_text()
    assert len(text)>300
    assert "https://" not in text and "token=" not in text and "\ufffd" not in text
    assert any("Vazir" in f[3] for f in p.get_fonts()), "Vazirmatn required"
    assert not any(b[3]>p.rect.height for b in p.get_text("blocks"))
    for link in p.get_links():
        assert not link.get("uri") and 0 <= link.get("page",-1) < len(doc)
    pix=p.get_pixmap(matrix=pdf.Matrix(.86,.86),alpha=False)
    pix.save("artifacts/page%d.png"%(number+1))
print('All pages have text and internal links only.')
