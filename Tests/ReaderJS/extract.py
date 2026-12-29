# Baut das Reader-JavaScript aus Shared/ für die Tests mit Node (CSS als Platzhalter).
# Aufruf: python3 Tests/ReaderJS/extract.py Shared/reader.js reader.js
import sys
js = open(sys.argv[1], encoding="utf-8").read()
open(sys.argv[2], "w", encoding="utf-8").write(js.replace("__CSS__", '"/* css */"'))
