"""Makes the app's page from the design version: python3 tools/page.py design.html
Takes out everything marked "sample only". The page uses the phone's own font."""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
s = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
s = re.sub(r"[ \t]*/\* sample only: start.*?/\* sample only: end \*/\n?", "", s, flags=re.S)
s = re.sub(r"<!-- sample only: start.*?<!-- sample only: end -->", "", s, flags=re.S)
s = re.sub(r"^.*/\* sample only: this line \*/\n", "", s, flags=re.M)
s = re.sub(r'<meta name="claude[^>]*>\n?', "", s)
s = re.sub(r"HT\?'Version '\+esc\(HT\.version\(\)\):'Sample \d+'", "'Version '+esc(HT.version())", s)
assert not re.search(r"sample|claude|https://fonts", s, re.I), re.findall(r".{0,40}(?:sample|claude).{0,40}", s, flags=re.I)
(root / "app/src/main/assets/index.html").write_text(s, encoding="utf-8")
print(len(s))
