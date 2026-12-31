"""Images de la fiche Google Play : python3 store/generer.py CAPTURES NAVIGATEUR [LANGUES] (demande Playwright et Pillow).
CAPTURES contient, pour fr, en, es et pt : frpc-live.png (1920 × 1200), fraddress.png, frrequest.png, frlive.png."""
import base64, io, os, re, sys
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
# Le motif vient de la page de l'ordinateur, l'icône des dessins de l'application.
page=open(D+'/../app/src/main/assets/viewer.html',encoding='utf-8').read()
motif=re.search(r'<svg viewBox="0 0 390 480".*?</svg>',page,re.S)[0].replace('0 0 390 480','0 0 390 340',1)
motif_css='<style>:root{--floor:#1735B5;--frame:#0E1530;--pc:#C9D4FF;--card:#fff}</style>'
def trait(n):
    s=open(f'{D}/../app/src/main/res/drawable/ic_launcher_{n}.xml').read()
    return ''.join(f'<path d="{d}" fill="#{c}"/>' for d,c in re.findall(r'pathData="([^"]+)" android:fillColor="#FF(\w+)"',s))
icone='<svg width=512 height=512 style="display:block" viewBox="18 18 72 72">'+trait('bg')+'<g transform="translate(54 54) scale(1.1) translate(-54 -54)">'+trait('fg')+'</g></svg>'
SHOTS=[('pc-live',(480,0,1920,1200)),('address',None),('request',None),('live',None)]
T={'fr-FR':(['Votre téléphone, en grand sur l’ordinateur','Tapez l’adresse dans le navigateur','Personne ne regarde sans votre accord','Pause, masquer, son : vous décidez'],'L’écran de votre téléphone sur l’ordinateur','Un navigateur suffit.'),
   'en-US':(['Your phone, bigger on your computer','Type the address in your browser','Nobody watches without your approval','Pause, hide, sound: you decide'],'Your phone screen on your computer','All it takes is a browser.'),
   'es-ES':(['Tu móvil, en grande en el ordenador','Escribe la dirección en el navegador','Nadie mira sin tu permiso','Pausa, ocultar, sonido: tú decides'],'La pantalla de tu móvil en el ordenador','Basta un navegador.'),
   'pt-BR':(['Seu celular, maior no computador','Digite o endereço no navegador','Ninguém vê sem a sua permissão','Pausar, ocultar, som: você decide'],'A tela do seu celular no computador','Basta um navegador.')}
if sys.argv[3:]: T={l:T[l] for l in sys.argv[3:]}
FOND=[('#FF6A45','#10141C'),('#DDE4FF','#10141C'),('#1B3FD6','#fff'),('#DDE4FF','#10141C')]
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=NAV); g=b.new_page()
    def rendre(html,l,h,f):
        g.set_viewport_size({'width':l,'height':h}); g.set_content(css+html); g.evaluate('document.fonts.ready')
        i=Image.open(io.BytesIO(g.screenshot())); i.convert('RGBA' if f.startswith('icone') else 'RGB').save(D+'/'+f)
    rendre(icone,512,512,'icone-512.png')
    for lang,(caps,titre,sous) in T.items():
        rendre(f'{motif_css}<body style="background:linear-gradient(#1B3FD6 404px,#1735B5 404px)"><div style="position:absolute;left:450px;top:0">{motif.replace('<svg ','<svg width=574 height=500 ',1)}</div><div style="position:absolute;left:52px;top:62px;width:400px;color:#fff"><b style="font-size:30px;font-weight:700">Reflet</b><div style="font-size:47px;line-height:1.08;font-weight:700;letter-spacing:-.02em;margin-top:24px">{titre}</div><div style="font-size:23px;margin-top:18px">{sous}</div></div>',1024,500,lang+'/banniere-1024x500.png')
        for n,((src,box),t,(fond,encre)) in enumerate(zip(SHOTS,caps,FOND),1):
            pc=box is not None
            pic=(f'<img src="{uri(im(lang[:2]+src,box))}" style="position:absolute;left:60px;top:640px;width:1400px;border:18px solid #10141C;border-radius:36px">' if pc else
                 f'<img src="{uri(im(lang[:2]+src))}" style="position:absolute;left:190px;top:400px;width:700px;border:16px solid #10141C;border-radius:72px">')
            rendre(f'<body style="background:{fond}"><div style="position:absolute;left:80px;top:{150 if pc else 110}px;width:920px;color:{encre};font-weight:700;font-size:{104 if pc else 84}px;line-height:1.06;letter-spacing:-.025em">{t}</div>{pic}',1080,1920,f'{lang}/capture-{n}.png')
    b.close()
