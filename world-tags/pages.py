"""Country folders for the sample tags, and index.html to show one country's tags at a time. Run by make_world_tags.py."""
import html, json, os
HERE = os.path.dirname(os.path.abspath(__file__))
APP = {"USA": "United States", "UK": "United Kingdom", "UAE": "United Arab Emirates"}
WHOLE = {"¥JP", "₩", "NT$", "₫", "Rp", "$CL"}
SHEETS = ["1-aisle-labels", "2-promo-labels", "3-electronic-and-peg", "4-fresh-produce-meat"]

def folder(country): return APP.get(country, country)

def price(a):
    c = a["price"][0] if isinstance(a["price"], list) else a["price"]
    whole = a["cur"] in WHOLE or a["cur"] + {"Japan": "JP", "Chile": "CL"}.get(a["country"], "") in WHOLE
    return f'{a["cur"]} ' + (f"{c // 100:,}" if whole else f"{c / 100:,.2f}")

def build():
    by = {}
    for f, a in json.load(open(HERE + "/answers.json")).items(): by.setdefault(folder(a["country"]), []).append((f, a))
    out, nav = [], []
    for c in sorted(by):
        n = 0; cards = []
        for f, a in by[c]:
            assert os.path.exists(f"{HERE}/{c}/{f}"), f
            title = a["store"] + (" · " + a["note"].split(",")[0] if a.get("hard") else "")
            name = a["product"] if a["brand"] == a["product"] else a["brand"] + " " + a["product"]
            cards.append((title, f, f"{name} · {price(a)}"))
        if c == "Philippines":
            cards += [(s[2:].replace("-", " ").capitalize() + " (many tags)", s + ".png", "See test-tags/ANSWERS.md") for s in SHEETS if os.path.exists(f"{HERE}/{c}/{s}.png")]
        e = html.escape
        nav.append(f'<button data-c="{e(c)}">{e(c)}<span>{len(cards)}</span></button>')
        out.append(f'<section data-c="{e(c)}"><h1>{e(c)}</h1><p>In Receiptify, set the country to <b>{e(c)}</b> before scanning.</p>' + "".join(
            f'<figure><h2>{e(t)}</h2><img src="{e(c)}/{f}" alt="{e(t)}"><details><summary>Show the correct answer</summary>{e(a)}</details></figure>' for t, f, a in cards) + "</section>")
    open(HERE + "/index.html", "w").write("""<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Sample price tags by country</title><style>
*{box-sizing:border-box}body{margin:0;font:16px system-ui,sans-serif;color:#1c1c1e;background:#e5e6eb;display:flex}
nav{width:250px;height:100vh;position:sticky;top:0;overflow:auto;padding:16px 10px;background:#fff;flex:none}
nav button{all:unset;box-sizing:border-box;display:flex;justify-content:space-between;width:100%;padding:9px 14px;border-radius:12px;cursor:pointer}
nav button:focus-visible{outline:2px solid #3478f6}nav button.on{background:#3a3a3c;color:#fff}nav span{opacity:.6}
main{flex:1;min-width:0;padding:32px 40px}section{display:none}section.on{display:block}h1{margin:0}p{color:#55555c;margin:6px 0 36px}
figure{margin:0 0 110px}h2{font-size:16px;margin:0 0 14px}img{display:block;max-width:min(100%,900px);max-height:78vh;border-radius:6px}img[src*="labels"],img[src*="-peg"],img[src*="-meat"]{max-width:100%;max-height:none}
details{margin-top:28px}summary{cursor:pointer;color:#55555c}</style><nav>""" + "".join(nav) + "</nav><main>" + "".join(out) + """</main><script>
const all=[...document.querySelectorAll('[data-c]')];
function show(){let c=decodeURIComponent(location.hash.slice(1));if(!all.some(e=>e.dataset.c===c))c='Philippines';all.forEach(e=>e.classList.toggle('on',e.dataset.c===c));scrollTo(0,0)}
document.querySelectorAll('nav button').forEach(b=>b.onclick=()=>{location.hash=encodeURIComponent(b.dataset.c)});addEventListener('hashchange',show);show()</script></html>""")
    print(len(by), "countries")

if __name__ == "__main__": build()
