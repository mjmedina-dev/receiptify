"""Mock supermarket price tags from around the world, for testing the scanner. Layouts follow each chain's style; prices and
offers are made up. Run: python3 make_world_tags.py   (needs firefox, zint, rsvg-convert, ffmpeg)"""
import base64, json, os, subprocess, sys, tempfile
HERE = os.path.dirname(os.path.abspath(__file__)); TMP = tempfile.mkdtemp()
CW, CH = 900, 560
tags = []

def bar(code, kind="13"):
    f = os.path.join(TMP, code + ".svg"); subprocess.run(["zint", "-b", kind, "-d", code, "-o", f, "--height=40", "--nobackground"], check=True)
    return "data:image/svg+xml;base64," + base64.b64encode(open(f, "rb").read()).decode()

def t(x, y, size, text, color="#111", w=400, extra=""):
    return f'<div style="left:{x}px;top:{y}px;font-size:{size}px;color:{color};font-weight:{w};{extra}">{text}</div>'
def rect(x, y, w, h, color, extra=""): return f'<div style="left:{x}px;top:{y}px;width:{w}px;height:{h}px;background:{color};{extra}"></div>'
def bc(x, y, w, code, kind="13"): return f'<img src="{bar(code, kind)}" style="left:{x}px;top:{y}px;width:{w}px;height:{w*.42:.0f}px;object-fit:fill">'
def up(big, small, s=.45): return f'{big}<span style="font-size:{s}em;vertical-align:top;line-height:1.35">{small}</span>'
def low(big, small, s=.5): return f'{big}<span style="font-size:{s}em">{small}</span>'
R = "right:%dpx;left:auto;"

def tag(id, country, store, w, h, bg, body, brand, product, price, cur, script="latin", note="", font="", rail="#3d4147"):
    tags.append(dict(id=id, country=country, store=store, w=w, h=h, bg=bg, body="".join(body), brand=brand, product=product, price=price, cur=cur, script=script, note=note, font=font, rail=rail))

# ---- North America
tag("us-walmart", "USA", "Walmart", 760, 330, "#fff", [t(24,16,34,"Great Value","#111",700), t(24,60,30,"Whole Vitamin D Milk"), t(24,98,26,"128 fl oz"), t(24,196,22,"2.7 ¢/fl oz","#333"), t(24,168,18,"Unit price","#333"), bc(24,232,190,"007874235186"), t(0,70,150,up("<span style='font-size:.45em;vertical-align:top;line-height:1.35'>$</span>3","42"),"#111",700,R%30)], "GREAT VALUE", "WHOLE VITAMIN D MILK", 342, "$", note="raised cents, unit price in ¢")
tag("us-kroger", "USA", "Kroger", 780, 350, "#fff", [rect(0,0,780,70,"#ffd400"), t(24,14,38,"SALE with Card","#c8102e",800), t(24,86,30,"CHEERIOS","#111",800), t(24,122,26,"HONEY NUT CEREAL"), t(24,154,22,"10.8 OZ"), rect(24,200,170,90,"#f58220"), t(36,206,16,"UNIT PRICE"), t(36,226,34,"27.7¢",w=700), t(36,264,16,"PER OUNCE"), t(0,90,140,"$2.99","#c8102e",800,R%24), t(0,256,26,"Reg $4.79","#111",400,R%30), bc(230,206,170,"001600012399")], "CHEERIOS", "HONEY NUT", 299, "$", note="card price against regular price")
tag("us-target", "USA", "Target", 760, 360, "#fff", [rect(0,0,760,74,"#cc0000"), t(24,16,34,"Circle offer: save 20%","#fff",700), t(24,86,120,"5.99","#111",700), t(24,222,28,"Good &amp; Gather Trail Mix","#111",700), t(24,256,24,"Cashew Cranberry Almond 14oz"), t(24,296,18,"$0.43/oz"), bc(540,250,190,"008523900123")], "GOOD & GATHER", "TRAIL MIX", 599, "$", note="price first, name under it")
tag("us-2for5", "USA", "Safeway", 740, 330, "#fff36b", [t(24,16,30,"LAY'S CLASSIC","#111",800), t(24,52,26,"POTATO CHIPS 8 OZ"), t(24,110,130,"2/$5","#c8102e",800), t(400,150,30,"MUST BUY 2"), t(400,190,26,"SINGLE PRICE $3.49"), bc(520,230,180,"002840019914")], "LAY'S", "CLASSIC POTATO CHIPS", 349, "$", note="multi-buy is printed bigger than the single price")
tag("ca-loblaws", "Canada", "Loblaws", 760, 330, "#fff", [t(24,20,30,"PC BLUE MENU","#111",800), t(24,58,26,"GREEK YOGURT / YOGOURT GREC"), t(24,92,24,"750 G"), t(0,120,130,"6.49","#111",800,R%30), t(24,190,22,"0.87/100 G"), bc(24,224,190,"006038312345")], "PC BLUE MENU", "GREEK YOGURT", 649, "$", note="two languages, no currency sign")
tag("mx-soriana", "Mexico", "Soriana", 760, 340, "#fff", [rect(0,0,760,60,"#e30613"), t(24,10,34,"PRECIO ESPECIAL","#fff",800), t(24,76,30,"LA COSTEÑA","#111",800), t(24,112,28,"FRIJOLES REFRITOS 580 G"), t(24,170,26,"Antes $32.50","#555"), t(0,150,140,up("$24","90"),"#e30613",800,R%30), t(24,206,20,"$42.93 x KG"), bc(24,240,180,"750101700123")], "LA COSTEÑA", "FRIJOLES REFRITOS", 2490, "$")
# ---- Europe
tag("uk-tesco", "UK", "Tesco", 780, 340, "#fff", [t(24,18,28,"Heinz Tomato Ketchup 700G","#111",700), t(24,70,96,"£3.90","#111",700), t(24,186,22,"55.7p per 100g"), bc(24,226,180,"500015700123"), rect(440,0,340,340,"#ffe600"), t(464,16,30,"Clubcard Price","#00539f",800), t(464,70,110,"£3.50","#00539f",800), t(464,200,24,"50p per 100g","#00539f"), t(464,290,18,"Offer ends 13/01","#00539f")], "HEINZ", "TOMATO KETCHUP", [390,350], "£", note="two prices side by side: with and without the card")
tag("uk-aldi", "UK", "Aldi", 760, 320, "#fff", [t(24,20,32,"BROOKLEA","#001e78",800), t(24,58,30,"Natural Yogurt","#111",700), t(24,96,24,"500g"), t(0,60,170,up("89","p",.5),"#111",800,R%40), t(24,190,22,"17.8p per 100g"), bc(24,224,170,"408860012345")], "BROOKLEA", "NATURAL YOGURT", 89, "£", note="pence only, no pound sign")
tag("de-edeka", "Germany", "Edeka", 780, 330, "#f4f4f0", [t(24,20,30,"BARILLA","#111",800), t(24,58,30,"Spaghetti No. 5"), t(24,96,24,"500 g Packung"), t(0,60,150,up("1,","79",.55),"#111",800,R%36), t(24,190,22,"1 kg = 3,58 €"), bc(24,226,170,"807680000012")], "BARILLA", "SPAGHETTI NO. 5", 179, "€", note="comma decimals, price per kg")
tag("de-lidl", "Germany", "Lidl", 780, 360, "#fff", [rect(400,40,360,240,"#e3000f"), t(24,24,30,"MILBONA","#111",800), t(24,62,30,"Frische Vollmilch 3,5 %"), t(24,100,24,"1-l-Packung"), t(420,50,40,"-20%","#fff000",800), t(420,100,150,"0.95","#fff",800), t(24,160,24,"UVP 1.19","#555"), t(24,206,20,"zzgl. Pfand 0.15"), t(24,250,20,"1 l = 0.95")], "MILBONA", "FRISCHE VOLLMILCH", 95, "€", note="white print on red, deposit, fat % looks like a price")
tag("fr-carrefour", "France", "Carrefour", 780, 340, "#fff", [t(24,20,30,"BONNE MAMAN","#111",800), t(24,58,28,"Confiture de fraises"), t(24,94,24,"370 g"), t(0,50,150,"2€<span style='font-size:.55em;vertical-align:top;line-height:1.4'>45</span>","#0e4da4",800,R%30), t(24,190,24,"Prix au kg : 6,62 €"), bc(24,232,170,"360858001234")], "BONNE MAMAN", "CONFITURE DE FRAISES", 245, "€", note="the euro sign is the decimal point")
tag("es-mercadona", "Spain", "Mercadona", 760, 330, "#fff", [t(24,22,30,"HACENDADO","#111",800), t(24,60,30,"Aceite de oliva virgen extra"), t(24,98,24,"Botella 1 L"), t(0,120,130,"8,95 €","#00843d",800,R%30), t(24,200,22,"8,95 €/L"), bc(24,234,160,"848000012345")], "HACENDADO", "ACEITE DE OLIVA VIRGEN EXTRA", 895, "€")
tag("it-esselunga", "Italy", "Esselunga", 780, 340, "#ffee00", [t(24,18,34,"SCONTO 30%","#d40000",800), t(24,70,30,"MUTTI","#111",800), t(24,106,28,"Passata di pomodoro 700 g"), t(24,160,26,"<s>€ 1,99</s>"), t(0,150,140,"€ 1,39","#d40000",800,R%30), t(24,210,22,"€ 1,99 al kg"), bc(24,244,160,"800510012345")], "MUTTI", "PASSATA DI POMODORO", 139, "€", note="struck-out price; discount already taken off")
tag("nl-ah", "Netherlands", "Albert Heijn", 760, 340, "#fff", [rect(0,0,760,76,"#ff7900"), t(24,14,42,"1+1 GRATIS","#fff",800), t(24,92,30,"DOUWE EGBERTS","#111",800), t(24,128,28,"Aroma rood filterkoffie 500 g"), t(0,190,120,low("8.","49",.6),"#111",800,R%30), t(24,220,22,"per kg 16.98")], "DOUWE EGBERTS", "AROMA ROOD", 849, "€", note="1+1 offer, no currency sign")
tag("pl-biedronka", "Poland", "Biedronka", 760, 330, "#fff", [t(24,20,30,"ŁACIATE","#111",800), t(24,58,28,"Mleko świeże 3,2% 1 l"), t(0,60,160,up("3","99",.5)+"<span style='font-size:.25em'>zł</span>","#d50032",800,R%30), t(24,180,22,"3,99 zł/l"), bc(24,220,170,"590082000123")], "ŁACIATE", "MLEKO ŚWIEŻE", 399, "zł", note="Polish letters; sign after the price")
tag("se-ica", "Sweden", "ICA", 760, 330, "#fff", [t(24,20,30,"ARLA KO","#111",800), t(24,58,28,"Mellanmjölk 1,5% 1L"), t(0,50,150,up("16","90",.5),"#e13205",800,R%40), t(24,180,22,"Jmf-pris 16,90 kr/lit"), bc(24,220,170,"731086500123")], "ARLA", "MELLANMJÖLK", 1690, "kr")
tag("ch-migros", "Switzerland", "Migros", 760, 320, "#fff", [t(24,22,30,"FREY","#111",800), t(24,60,30,"Milchschokolade / Chocolat au lait"), t(24,98,24,"100 g"), t(0,130,140,"2.–","#ff6600",800,R%40), t(24,200,22,"2.00/100 g"), bc(24,232,150,"761680012345")], "FREY", "MILCHSCHOKOLADE", 200, "CHF", note="a dash for no cents")
tag("tr-migros", "Türkiye", "Migros", 760, 330, "#fff", [t(24,20,30,"PINAR","#111",800), t(24,58,28,"Süt Yarım Yağlı 1 L"), t(0,60,140,up("₺44","95",.5),"#f47b20",800,R%30), t(24,180,20,"Birim fiyat: 44,95 TL/L"), t(24,150,20,"KDV dahil"), bc(24,214,170,"869057412345")], "PINAR", "SÜT YARIM YAĞLI", 4495, "₺")
tag("ru-style", "Russia", "Pyaterochka", 760, 330, "#fff", [t(24,20,28,"ПРОСТОКВАШИНО","#111",800), t(24,56,26,"Молоко 2,5% 930 мл"), t(0,60,150,up("89","99",.45),"#111",800,R%30), bc(24,210,180,"460160012345")], "ПРОСТОКВАШИНО", "МОЛОКО", 8999, "₽", script="cyrillic")
tag("bg-dual", "Bulgaria", "Lidl", 760, 330, "#fff", [t(24,20,30,"PILOS","#111",800), t(24,58,28,"Краве масло 125 г"), t(0,40,100,"2.29 €","#111",800,R%30), t(0,160,70,"4.48 лв.","#444",700,R%30), bc(24,214,160,"405648912345")], "PILOS", "КРАВЕ МАСЛО", 229, "€", script="cyrillic", note="the same price in two currencies")
# ---- Oceania, Africa, Middle East
tag("au-woolworths", "Australia", "Woolworths", 780, 350, "#ffe800", [t(24,14,46,"SPECIAL","#c8102e",800), t(24,76,28,"Arnott's Tim Tam Original 200g","#111",700), t(24,120,150,up("<span style='font-size:.45em;vertical-align:top;line-height:1.35'>$</span>3","00",.45),"#111",800), t(400,150,34,"SAVE $3.00","#c8102e",800), t(400,196,28,"WAS $6.00"), t(400,240,24,"$1.50 per 100g"), bc(560,270,170,"931007212345")], "ARNOTT'S", "TIM TAM ORIGINAL", 300, "$", note="price, saving and was-price together")
tag("au-coles-esl", "Australia", "Coles", 740, 300, "#f3f3ee", [rect(0,0,170,300,"#111"), t(18,30,34,"PRICES<br>DROPPED","#fff",800), t(190,16,110,"$11","#111",800), t(190,160,26,"Kleenex Facial Tissue 3 x 95pk","#111",700), t(190,200,20,"$3.86 per 100ea"), t(190,232,20,"Was $13.50 Nov 2026"), bc(560,210,150,"931008812345")], "KLEENEX", "FACIAL TISSUE", 1100, "$", rail="#d4141c", note="electronic label, whole dollars")
tag("za-shoprite", "South Africa", "Shoprite", 760, 330, "#ffeb00", [t(24,20,30,"ALBANY","#111",800), t(24,58,28,"SUPERIOR BROWN BREAD 700g"), t(0,90,150,"R17<span style='font-size:.5em;vertical-align:top;line-height:1.3'>99</span>","#e2001a",800,R%30), t(24,190,22,"R2.57 per 100g"), bc(24,224,170,"600104012345")], "ALBANY", "SUPERIOR BROWN BREAD", 1799, "R")
tag("ae-carrefour", "UAE", "Carrefour", 780, 340, "#fff", [t(24,20,30,"ALMARAI","#111",800), t(24,58,28,"Fresh Laban Full Fat 1L"), t(24,100,32,"لبن طازج كامل الدسم","#111",700), t(0,90,130,low("7.","25",.6),"#0e4da4",800,R%110), t(0,190,30,"AED","#0e4da4",800,R%30), bc(24,220,180,"628100712345")], "ALMARAI", "FRESH LABAN", 725, "AED", note="English and Arabic")
tag("eg-arabic", "Egypt", "Arabic-only", 760, 320, "#fff", [t(0,20,40,"جهينة","#111",800,R%30), t(0,76,34,"حليب كامل الدسم ١ لتر","#111",600,R%30), t(40,110,120,"٤٢٫٥٠","#c8102e",800), t(40,250,30,"جنيه")], "جهينة", "حليب", 4250, "EGP", script="arabic", note="Arabic digits")
# ---- Asia
tag("in-dmart", "India", "DMart", 760, 330, "#fff", [t(24,18,28,"TATA SALT","#111",800), t(24,54,26,"Vacuum Evaporated Iodised 1 kg"), t(24,120,30,"MRP ₹30.00","#555"), t(24,160,34,"You Save ₹4.00","#0a7d34",700), t(0,110,120,"₹26","#0a7d34",800,R%40), t(0,250,24,"DMart Price","#0a7d34",700,R%40), bc(24,226,150,"890412345678")], "TATA SALT", "VACUUM EVAPORATED IODISED", 2600, "₹", note="MRP is not what you pay")
tag("jp-aeon", "Japan", "Aeon", 760, 340, "#fff", [t(24,18,28,"キッコーマン","#111",800), t(24,54,28,"しょうゆ 1L"), t(24,120,24,"本体価格","#111",700), t(24,140,120,low("298","円",.4),"#d7000f",800), t(400,190,24,"税込"), t(400,214,50,"321.84円"), bc(520,40,190,"490151512345")], "キッコーマン", "しょうゆ", [29800,32184,32100], "¥", script="cjk", note="before-tax price printed bigger than the one you pay")
tag("jp-latin", "Japan", "Convenience store", 740, 300, "#fff", [t(24,24,34,"KIT KAT mini 12P","#111",800), t(24,70,26,"Nestlé"), t(0,90,130,"¥1,280","#111",800,R%30), t(0,236,24,"(税込)","#111",400,R%30)], "KIT KAT", "MINI", 128000, "¥", note="no decimals: a comma for thousands")
tag("kr-emart", "South Korea", "Emart", 760, 330, "#ffd200", [t(24,18,34,"농심 신라면","#111",800), t(24,64,26,"120g x 5입"), t(0,100,130,"4,150<span style='font-size:.4em'>원</span>","#111",800,R%30), t(24,200,22,"100g당 692원"), bc(24,232,150,"880104312345")], "농심", "신라면", 415000, "₩", script="cjk")
tag("cn-hema", "China", "Supermarket", 760, 330, "#fff", [t(24,18,34,"蒙牛 纯牛奶","#111",800), t(24,64,26,"250ml*16盒"), t(0,80,130,"¥49.90","#e60012",800,R%30), t(24,200,24,"会员价 ¥45.90","#e60012",700)], "蒙牛", "纯牛奶", 4990, "¥", script="cjk", note="member price")
tag("tw-esl", "Taiwan", "PX Mart", 760, 320, "#f3f3ee", [t(24,24,32,"能多益 Nutella","#111",800), t(24,68,28,"榛果可可醬180g"), rect(480,0,280,320,"#c8102e"), t(540,20,40,"促銷價","#fff",700), t(530,80,140,"99","#fff",800), t(560,250,34,"<s>112</s>","#fff"), bc(24,190,200,"471234567890")], "NUTELLA", "NUTELLA", 9900, "NT$", script="cjk", note="electronic label seen in a real photo: sale price on red", rail="#dfe3e6")
tag("th-bigc", "Thailand", "Big C", 760, 330, "#fff", [t(24,20,30,"MAMA","#111",800), t(24,58,32,"บะหมี่กึ่งสำเร็จรูป ต้มยำกุ้ง"), t(24,106,24,"55 g x 10"), t(0,100,130,"฿65.00","#e2001a",800,R%30), bc(24,220,170,"885012312345")], "MAMA", "บะหมี่", 6500, "฿", script="thai")
tag("vn-winmart", "Vietnam", "WinMart", 780, 330, "#fff", [t(24,20,30,"VINAMILK","#111",800), t(24,58,28,"Sữa tươi tiệt trùng có đường 1L"), t(0,120,120,"36.500<span style='font-size:.5em;vertical-align:top;line-height:1.2'>đ</span>","#d71920",800,R%30), bc(24,220,170,"893467312345")], "VINAMILK", "SỮA TƯƠI", 3650000, "₫", note="a point for thousands, large numbers")
tag("id-indomaret", "Indonesia", "Indomaret", 760, 330, "#fff", [rect(0,0,760,54,"#0055a5"), t(24,8,30,"HARGA HEMAT","#fff",800), t(24,68,30,"INDOMIE","#111",800), t(24,104,28,"MIE GORENG SPESIAL 85G"), t(0,150,120,"Rp 3.100","#e4002b",800,R%30), bc(24,224,170,"089686012345")], "INDOMIE", "MIE GORENG SPESIAL", 310000, "Rp")
tag("sg-fairprice", "Singapore", "FairPrice", 760, 330, "#fff", [t(24,20,30,"MILO","#111",800), t(24,58,28,"Activ-Go Chocolate Malt Powder 1kg"), t(0,110,130,up("$11","95",.5),"#e4002b",800,R%30), t(24,190,22,"$1.20/100g"), bc(24,224,170,"888801212345")], "MILO", "CHOCOLATE MALT", 1195, "$")
tag("my-aeon", "Malaysia", "Aeon Big", 760, 330, "#fff", [t(24,20,30,"ADABI","#111",800), t(24,58,28,"SERBUK KARI DAGING 250G"), t(0,100,130,low("RM 5.","60",.6),"#a3238e",800,R%30), bc(24,220,170,"955612312345")], "ADABI", "SERBUK KARI DAGING", 560, "RM")
tag("ph-sm", "Philippines", "SM", 760, 340, "#eef0fa", [t(24,24,44,"SM BONUS","#1b2350",600), t(24,130,34,"WASHED","#1b2350",600), t(24,168,34,"SUGAR","#1b2350",600), t(24,240,28,"1KL","#1b2350"), t(0,10,170,up("<span style='font-size:.4em;vertical-align:top;line-height:1.35'>₱</span>70","00",.35),"#1b2350",800,R%60), bc(400,220,300,"0480222204073600007000","20")], "SM BONUS", "WASHED SUGAR", 7000, "₱", rail="#f2c200", note="the layout from your sugar photo")
import random; random.seed(4)
def hand(text):  # Uneven letters, like marker pen on card: each one leans, sits and is sized a little differently.
    return "".join(f'<span style="display:inline-block;transform:rotate({random.uniform(-7,7):.1f}deg) translateY({random.uniform(-.05,.05):.2f}em) scale({random.uniform(.92,1.08):.2f});font-style:italic">{"&nbsp;" if c == " " else c}</span>' for c in text)
tag("ph-handwritten", "Philippines", "Public market", 760, 330, "#fff27a", [t(40,30,64,hand("SAYOTE"),"#15308a",600), t(40,120,150,hand("₱45.00"),"#15308a",700), t(480,250,44,hand("per kilo"),"#15308a",500)], "SAYOTE", "SAYOTE", 4500, "₱", note="marker pen on card, letters uneven")
# ---- South America
tag("br-atacadao", "Brazil", "Atacadão", 780, 350, "#ffe600", [t(24,18,30,"CAMIL","#111",800), t(24,54,28,"ARROZ BRANCO TIPO 1 5KG"), t(24,120,26,"VAREJO (1 un.)"), t(24,150,100,"R$ 29,90","#111",800), t(500,120,24,"A PARTIR DE 6 UN."), t(500,160,64,"R$ 26,49","#d40000",800), bc(24,276,140,"789600612345")], "CAMIL", "ARROZ BRANCO", 2990, "R$", note="retail and wholesale price on one tag")
tag("cl-jumbo", "Chile", "Jumbo", 760, 330, "#fff", [t(24,20,30,"SOPROLE","#111",800), t(24,58,28,"Yogur Batido Frutilla 120 g"), t(0,110,140,"$1.290","#00953a",800,R%30), t(24,200,22,"$10.750 x KG"), bc(24,232,150,"780290012345")], "SOPROLE", "YOGUR BATIDO FRUTILLA", 129000, "$", note="$ with a point for thousands: $1.290 is 1290 pesos")

CSS = """*{box-sizing:border-box;margin:0}body{background:#888;width:1800px;font-family:'Open Sans','Noto Sans','Noto Sans CJK JP','Noto Sans Thai','Noto Naskh Arabic',sans-serif}
.g{display:grid;grid-template-columns:900px 900px}.c{width:900px;height:560px;position:relative;overflow:hidden;display:flex;align-items:center;justify-content:center}
.t{position:relative;box-shadow:0 5px 14px rgba(0,0,0,.45);overflow:hidden}.t>*{position:absolute;white-space:nowrap;line-height:1.1}
.t::after{content:"";position:absolute;inset:0;background:linear-gradient(100deg,rgba(255,255,255,0) 60%,rgba(255,255,255,.22) 72%,rgba(255,255,255,0) 84%)}"""
def cell(x): return f'<div class="c" style="background:linear-gradient({x["rail"]},{x["rail"]} 80%,#1d1f22)"><div class="t" style="width:{x["w"]}px;height:{x["h"]}px;background:{x["bg"]}">{x["body"]}</div></div>'
def run(*a): subprocess.run(a, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

sys.path.insert(0, HERE); import pages
where = {x["id"]: f'{HERE}/{pages.folder(x["country"])}' for x in tags}
for d in where.values(): os.makedirs(d, exist_ok=True)
rows = (len(tags) + 1) // 2; f = TMP + "/a.html"
open(f, "w").write(f'<meta charset=utf-8><style>{CSS}</style><div class=g>{"".join(map(cell, tags))}</div>')
run("firefox", "--headless", "--no-remote", "--profile", TMP, f"--window-size=1800,{rows*CH}", "--screenshot", TMP + "/a.png", "file://" + f)
ps = [subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-i", TMP + "/a.png", "-vf", f"crop={CW}:{CH}:{i%2*CW}:{i//2*CH}", f'{where[x["id"]]}/{x["id"]}.png']) for i, x in enumerate(tags)]
assert not any(p.wait() for p in ps)

# The same tags as a shopper really sees them.
HARD = {
 "dark-aisle": ("us-walmart", "eq=brightness=-0.32:contrast=0.7,noise=alls=22:allf=t"),
 "blurry": ("uk-aldi", "gblur=sigma=5"),
 "tilted": ("es-mercadona", "rotate=0.21:c=0x3d4147"),
 "from-the-side": ("de-edeka", "perspective=x0=0:y0=0:x1=W:y1=-120:x2=0:y2=H:x3=W:y3=H+120:sense=source"),
 "glare": ("sg-fairprice", "format=gbrp,geq=r='min(255,r(X,Y)+330*exp(-pow((X-640)/90,2)))':g='min(255,g(X,Y)+330*exp(-pow((X-640)/90,2)))':b='min(255,b(X,Y)+330*exp(-pow((X-640)/90,2)))'"),
 "curled": ("my-aeon", "format=yuv444p,geq=lum='lum(X,Y+34*sin(X/900*PI*2))':cb='cb(X,Y+34*sin(X/900*PI*2))':cr='cr(X,Y+34*sin(X/900*PI*2))'"),
 "far-away": ("mx-soriana", "scale=300:-1,pad=900:560:300:187:0x3d4147"),
 "half-covered": ("za-shoprite", "drawbox=x=60:y=100:w=300:h=110:color=0x774422:t=fill"),
 "upside-down": ("ph-sm", "hflip,vflip"),
 "scratched": ("my-aeon", "drawbox=x=300:y=150:w=3:h=300:color=white@0.9:t=fill,drawbox=x=520:y=200:w=2:h=220:color=white@0.9:t=fill,drawbox=x=80:y=300:w=740:h=3:color=0xdddddd@0.8:t=fill,drawbox=x=90:y=190:w=500:h=2:color=0xdddddd@0.8:t=fill,rotate=0.05:c=0x3d4147"),
 "flicker": ("id-indomaret", "format=yuv444p,geq=lum='lum(X,Y)*(0.72+0.28*sin(Y/18))':cb='cb(X,Y)':cr='cr(X,Y)'"),
 "warm-light": ("in-dmart", "colorbalance=rm=.45:bm=-.5:rh=.3:bh=-.5"),
}
ps = [subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-i", f"{where[src]}/{src}.png", "-vf", v, "-frames:v", "1", f"{where[src]}/{k}.png"]) for k, (src, v) in HARD.items()]
bad = [k for p, k in zip(ps, HARD) if p.wait()]
if bad: print("could not make", bad)
by = {x["id"]: x for x in tags}
keep = ("country", "store", "brand", "product", "price", "cur", "script", "note")
ans = {f'{x["id"]}.png': {k: x[k] for k in keep} for x in tags}
ans.update({f"{k}.png": {**{q: by[s][q] for q in keep}, "hard": True, "note": k.replace("-", " ") + ", from " + s} for k, (s, _) in HARD.items()})
ans["us-kroger.png"]["price"] = [299, 479]  # With the store's card, and without.
json.dump(ans, open(HERE + "/answers.json", "w"), ensure_ascii=False, indent=1)
print(len(tags), "tags,", len(HARD), "hard ones")
pages.build()
