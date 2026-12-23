"""Makes the app's page from the design version: python3 tools/page.py design.html
Takes out everything marked "sample only" and puts the fonts inside the page, so the app works offline."""
import base64, pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
s = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
s = re.sub(r"[ \t]*/\* sample only: start.*?/\* sample only: end \*/\n?", "", s, flags=re.S)
s = re.sub(r"<!-- sample only: start.*?<!-- sample only: end -->", "", s, flags=re.S)
s = re.sub(r"^.*/\* sample only: this line \*/\n", "", s, flags=re.M)
s = re.sub(r'<meta name="claude[^>]*>\n?', "", s)
face = lambda name, weight, file: "@font-face{font-family:'%s';font-weight:%d;src:url(data:font/woff2;base64,%s)}" % (
    name, weight, base64.b64encode((root / "fonts" / file).read_bytes()).decode())
fonts = "\n".join([face("DM Serif Display", 400, "dm-serif-display-400.woff2"),
                   face("Nanum Myeongjo", 400, "nanum-myeongjo-400.woff2"),
                   face("Nanum Myeongjo", 700, "nanum-myeongjo-700.woff2")])
s, n = re.subn(r'<link rel="stylesheet" href="https://fonts[^>]*>', lambda m: "<style>\n" + fonts + "\n</style>", s)
s = s.replace("HT?'Version '+esc(HT.version()):'Sample 3'", "'Version '+esc(HT.version())")
s = re.sub(r"HT\?'Version '\+esc\(HT\.version\(\)\):'Sample \d+'", "'Version '+esc(HT.version())", s)
assert n == 1 and not re.search(r"sample|claude", s, re.I), re.findall(r".{0,40}(?:sample|claude).{0,40}", s, flags=re.I)
(root / "app/src/main/assets/index.html").write_text(s, encoding="utf-8")
print(len(s))
