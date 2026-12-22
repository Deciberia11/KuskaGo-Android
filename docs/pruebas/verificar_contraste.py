from pathlib import Path
import re,json
root=Path(__file__).resolve().parents[2]
file=root/'app/src/main/java/pe/kuskago/app/ui/theme/Theme.kt'
source=file.read_text(encoding='utf-8')
definitions={m.group(1):m.group(2).split('//')[0].strip() for m in re.finditer(r'\bval\s+(\w+)\s*(?:get\(\)\s*)?=\s*(.*?)(?=;\s*val\s|\n)',source)}
def color(name,level,depth=0):
 assert depth<20
 expression=definitions.get(name,name).strip()
 if expression.startswith('when (contrastLevel)'):
  branches=dict(re.findall(r'(2|1|else)\s*->\s*(.*?)(?:;|\})',expression))
  return color(branches.get(str(level),branches['else']),level,depth+1)
 if expression.startswith('if '):
  match=re.fullmatch(r'if \(contrastLevel (==|>) (\d+)\) (.*?) else (.*)',expression)
  assert match,expression
  op,n,a,b=match.groups(); use_a=level==int(n) if op=='==' else level>int(n)
  return color(a if use_a else b,level,depth+1)
 match=re.fullmatch(r'Color\(0xFF([0-9A-Fa-f]{6})\)',expression)
 if match:return match.group(1).upper()
 if expression in ['Color.White','Color.Black']:return 'FFFFFF' if expression=='Color.White' else '000000'
 return color(expression,level,depth+1)
def luminance(h):
 values=[int(h[i:i+2],16)/255 for i in (0,2,4)]
 linear=[v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in values]
 return sum(a*b for a,b in zip(linear,[.2126,.7152,.0722]))
def contrast(a,b):
 low,high=sorted([luminance(a),luminance(b)]);return (high+.05)/(low+.05)
assert contrast('FFFFFF','000000')==21
pairs=[('Ink','Bg',4.5),('Muted','Bg',4.5),('Muted2','White',4.5),('Faint','White',4.5),
 ('Label','White',4.5),('White','Green',4.5),('GreenDark','GreenSoft',4.5),
 ('Muted','GreenSoft',4.5),('WarnText','WarnBg',4.5),('SkyText','SkyBg',4.5),
 ('PurpleText','PurpleBg',4.5),('TerracotaText','OrangeBg',4.5),('ErrorTitle','ErrorBg',4.5),
 ('ErrorBody','ErrorBg',4.5),('Border','White',3),('Border','Bg',3),('GreenSoftBorder','GreenSoft',3),
 ('WarnBorder','WarnBg',3),('SkyBorder','SkyBg',3),('PurpleBorder','PurpleBg',3),('OrangeBorder','OrangeBg',3),('ErrorBorder','ErrorBg',3)]
results=[]
for level in range(3):
 for fg,bg,minimum in pairs:
  a,b=color(fg,level),color(bg,level);ratio=contrast(a,b)
  results.append(dict(level=level,foreground=fg,background=bg,fg=a,bg=b,ratio=round(ratio,3),minimum=minimum,passed=ratio>=minimum))
(root/'docs/pruebas/contraste-verificado.json').write_text(json.dumps(results,indent=2),encoding='utf-8')
failures=[r for r in results if not r['passed']]
if failures:
 print(json.dumps(failures,indent=2));raise SystemExit(1)
print(f'{len(results)} pares/niveles cumplen los umbrales calculados. No equivale a certificar todas las pantallas.')
print('Botón principal blanco/verde:',[(level,round(contrast(color('White',level),color('Green',level)),2)) for level in range(3)])
