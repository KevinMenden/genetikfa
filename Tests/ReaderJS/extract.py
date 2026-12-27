# Zieht das Reader-JavaScript aus ReaderScript.swift, damit es mit Node getestet werden kann.
import sys
src = open(sys.argv[1], encoding="utf-8").read()
js = src.split('static let js = #"""', 1)[1].split('"""#', 1)[0]
open(sys.argv[2], "w", encoding="utf-8").write(js.replace("__CSS__", '"/* css */"'))
