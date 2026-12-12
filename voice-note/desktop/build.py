# index.html 안에 vn.py와 converter.js를 넣습니다: python3 desktop/build.py
import json, os, re
d = os.path.dirname(os.path.abspath(__file__))
page = os.path.join(d, '..', 'index.html')
vn = open(os.path.join(d, 'vn.py'), encoding='utf-8').read()
js = open(os.path.join(d, 'converter.js'), encoding='utf-8').read()
block = ('<!--VN-START--><script>\nconst VN_PY=' + json.dumps(vn, ensure_ascii=False).replace('<', '\\u003c') +
         ';\n' + js + '\n</script><!--VN-END-->')
s = open(page, encoding='utf-8').read()
if '<!--VN-START-->' in s:
    s = re.sub(r'<!--VN-START-->.*?<!--VN-END-->', lambda m: block, s, flags=re.S)
else:
    s = s.replace('</body>', block + '\n</body>')
open(page, 'w', encoding='utf-8').write(s)
print('ok', len(s))
