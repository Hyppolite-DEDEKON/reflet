"""Images de la fiche Google Play : python3 store/generer.py CAPTURES NAVIGATEUR (demande Playwright et Pillow)."""
import base64, io, os, sys
from PIL import Image
from playwright.sync_api import sync_playwright
D=os.path.dirname(os.path.abspath(__file__)); C,NAV=sys.argv[1:3]; F=D+'/../app/src/main/assets/fonts/'
def uri(i):
    o=io.BytesIO(); i.save(o,'PNG'); return 'data:image/png;base64,'+base64.b64encode(o.getvalue()).decode()
def im(n,box=None):
    i=Image.open(f'{C}/{n}.png').convert('RGB'); return i.crop(box) if box else i
font=''.join("@font-face{font-family:S;font-weight:%s;src:url(data:font/ttf;base64,%s)}"%(w,base64.b64encode(open(F+f'sg{w}.ttf','rb').read()).decode()) for w in (400,600,700))
css='<meta charset=utf-8><style>'+font+'*{margin:0;box-sizing:border-box}body{font-family:S;overflow:hidden;position:relative}</style>'
hexa=lambda p:'#%02x%02x%02x'%p
w=im('welcome'); art=w.crop((60,250,1080,1145)); haut,bas=hexa(w.getpixel((20,400))),hexa(w.getpixel((20,1100)))
sol=next(y for y in range(895) if hexa(art.getpixel((2,y)))==bas)*500/895
SHOTS=[('pc-live',(480,0,1920,1200)),('address',None),('request',None),('live',None)]
T={'fr-FR':(['Votre téléphone, en grand sur l’ordinateur','Tapez l’adresse dans le navigateur','Personne ne regarde sans votre accord','Pause, masquer, son : vous décidez'],'L’écran de votre téléphone sur l’ordinateur','Un navigateur suffit.'),
   'en-US':(['Your phone, bigger on your computer','Type the address in your browser','Nobody watches without your approval','Pause, hide, sound: you decide'],'Your phone screen on your computer','All it takes is a browser.')}
FOND=[('#1B3FD6','#fff'),('#DDE4FF','#10141C'),('#FF6A45','#10141C'),('#DDE4FF','#10141C')]
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=NAV); g=b.new_page()
    def rendre(html,l,h,f):
        g.set_viewport_size({'width':l,'height':h}); g.set_content(css+html); g.evaluate('document.fonts.ready')
        i=Image.open(io.BytesIO(g.screenshot())); i.convert('RGBA' if f.startswith('icone') else 'RGB').save(D+'/'+f)
    rendre('<svg width=512 height=512 style="display:block;background:#1B3FD6" viewBox="18 18 72 72" fill=none><path d="M34,36H72Q76,36 76,40V62Q76,66 72,66H34Q30,66 30,62V40Q30,36 34,36Z" stroke="#fff" stroke-width=5 /><path d="M64,46H76Q81,46 81,51V71Q81,76 76,76H64Q59,76 59,71V51Q59,46 64,46Z" fill="#FF6A45" stroke="#1B3FD6" stroke-width=4 /></svg>',512,512,'icone-512.png')
    for lang,(caps,titre,sous) in T.items():
        rendre(f'<body style="background:linear-gradient({haut} {sol}px,{bas} {sol}px)"><img src="{uri(art)}" style="position:absolute;right:0;top:0;height:500px"><div style="position:absolute;left:52px;top:62px;width:400px;color:#fff"><b style="font-size:30px;font-weight:700">Reflet</b><div style="font-size:47px;line-height:1.08;font-weight:700;letter-spacing:-.02em;margin-top:24px">{titre}</div><div style="font-size:23px;margin-top:18px">{sous}</div></div>',1024,500,lang+'/banniere-1024x500.png')
        for n,((src,box),t,(fond,encre)) in enumerate(zip(SHOTS,caps,FOND),1):
            pc=box is not None
            pic=(f'<img src="{uri(im(src,box))}" style="position:absolute;left:60px;top:640px;width:1400px;border:18px solid #10141C;border-radius:36px">' if pc else
                 f'<img src="{uri(im(src))}" style="position:absolute;left:190px;top:400px;width:700px;border:16px solid #10141C;border-radius:72px">')
            rendre(f'<body style="background:{fond}"><div style="position:absolute;left:80px;top:{150 if pc else 110}px;width:920px;color:{encre};font-weight:700;font-size:{104 if pc else 84}px;line-height:1.06;letter-spacing:-.025em">{t}</div>{pic}',1080,1920,f'{lang}/capture-{n}.png')
    b.close()
