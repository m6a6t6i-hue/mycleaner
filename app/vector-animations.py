# Vector animation source supplied in Mylean_Vector_Animations.zip.
# Standard-library-only SVG generation; no raster/GIF dependencies.
import math, xml.etree.ElementTree as E, base64, json, pathlib, re
T=math.tau; G='#54ee91'; H='#b9ffcf'; D='#173b2a'
NS='http://www.w3.org/2000/svg'; E.register_namespace('',NS)
def node(p,tag,**a):
 e=E.Element('{'+NS+'}'+tag,{k.replace('_','-'):str(round(v,3) if isinstance(v,float) else v) for k,v in a.items()})
 if p is not None:p.append(e)
 return e
def c(p,x,y,r,fill=G,stroke='none',sw=1,o=1):return node(p,'circle',cx=x,cy=y,r=r,fill=fill,stroke=stroke,stroke_width=sw,opacity=o)
def l(p,x,y,X,Y,col=G,w=2,o=1):return node(p,'line',x1=x,y1=y,x2=X,y2=Y,stroke=col,stroke_width=w,stroke_linecap='round',opacity=o)
def r(p,x,y,w,h,rx=8,fill=D,stroke='none',sw=1,o=1):return node(p,'rect',x=x,y=y,width=w,height=h,rx=rx,fill=fill,stroke=stroke,stroke_width=sw,opacity=o)
def path(p,d,fill='none',stroke=G,w=2,o=1):return node(p,'path',d=d,fill=fill,stroke=stroke,stroke_width=w,stroke_linecap='round',stroke_linejoin='round',opacity=o)
def arc(p,x,y,rad,a,b,col=G,w=2,o=1):
 A=a*T/360; B=b*T/360;return path(p,f'M {x+rad*math.cos(A):.3f} {y+rad*math.sin(A):.3f} A {rad} {rad} 0 0 1 {x+rad*math.cos(B):.3f} {y+rad*math.sin(B):.3f}',stroke=col,w=w,o=o)
def base(h=300):
 s=node(None,'svg',width=360,height=h,viewBox=f'0 0 360 {h}');d=node(s,'defs');g=node(d,'radialGradient',id='halo')
 for off,co,op in [('0%','#216544',.42),('65%','#143d29',.16),('100%','#143d29',0)]:node(g,'stop',offset=off,stop_color=co,stop_opacity=op)
 for id,a,b in [('green','#a1ffc0','#1abd64'),('dark','#28523c','#12271e'),('button','#83f7a4','#22c469')]:
  g=node(d,'linearGradient',id=id,x1='0%',y1='0%',x2='100%',y2='100%');node(g,'stop',offset='0%',stop_color=a);node(g,'stop',offset='100%',stop_color=b)
 g=node(d,'linearGradient',id='shine');node(g,'stop',offset='0%',stop_color='white',stop_opacity=0);node(g,'stop',offset='50%',stop_color='white',stop_opacity=.42);node(g,'stop',offset='100%',stop_color='white',stop_opacity=0)
 node(s,'ellipse',cx=180,cy=h/2,rx=178,ry=h*.49,fill='url(#halo)');return s,d
def ease(x):return x*x*(3-2*x)
def star(p,x,y,rad,o):return path(p,f'M {x} {y-rad} Q {x+rad*.18} {y-rad*.18} {x+rad} {y} Q {x+rad*.18} {y+rad*.18} {x} {y+rad} Q {x-rad*.18} {y+rad*.18} {x-rad} {y} Q {x-rad*.18} {y-rad*.18} {x} {y-rad} Z',H,'none',0,o)
def scan(t):
 s,d=base();x=180;y=150
 for R in [52,82,111]:c(s,x,y,R,'none','#326346',1,.65)
 for i in range(48):
  a=T*i/48; rr=124 if i%4==0 else 120;l(s,x+116*math.cos(a),y+116*math.sin(a),x+rr*math.cos(a),y+rr*math.sin(a),G,1.3,.55 if i%4==0 else .2)
 for a in range(0,360,90):
  a=a*T/360;l(s,x+29*math.cos(a),y+29*math.sin(a),x+110*math.cos(a),y+110*math.sin(a),G,1,.2)
 a=360*t-90
 for k in range(16):
  A=(a-k*5-5)*T/360;B=(a-k*5)*T/360;path(s,f'M 180 150 L {180+111*math.cos(A)} {150+111*math.sin(A)} A 111 111 0 0 1 {180+111*math.cos(B)} {150+111*math.sin(B)} Z',G,'none',0,.19*(1-k/16)**1.5)
 for w,o in [(12,.05),(6,.15),(2.5,1)]:arc(s,x,y,112,a-65,a,H,w,o)
 l(s,x,y,x+110*math.cos(a*T/360),y+110*math.sin(a*T/360),H,1.7,.9)
 for X,Y in [(131,85),(218,100),(102,169),(247,177),(166,226),(211,204)]:
  age=((a-math.degrees(math.atan2(Y-y,X-x)))%360)/360;v=math.exp(-age*9);c(s,X,Y,5+v*9,'none',G,1,.1+.7*v);c(s,X,Y,2.4+v*1.7,G,'none',1,.3+.7*v)
 c(s,x,y,31,'#112d21','#4a9564',1.5);r(s,162,138,36,25,6,'url(#dark)',H,1.5);l(s,167,150,193,150,H,1.3);c(s,169,157,2);c(s,176,157,1.4,G,'none',1,.6);return s
def recover(t):
 s,d=base();x=180;y=150
 for R in [82,113]:c(s,x,y,R,'none','#326346',1,.5)
 for i in range(3):
  a=360*t+i*120;arc(s,x,y,101,a,a+53,G,2.4,.7);a=(a+53)*T/360;c(s,x+101*math.cos(a),y+101*math.sin(a),3.7,H)
 for i in range(5):
  u=(t+i/5)%1;R=126-105*ease(u);a=T*(u*.47+i/5)-math.pi/2;X=x+R*math.cos(a);Y=y+R*math.sin(a);o=min(1,u*7,(1-u)*7);sc=.55+.35*math.sin(math.pi*u);g=node(s,'g',opacity=o);g2=node(g,'g',transform=f'translate({X} {Y})');g3=node(g2,'g',transform=f'scale({sc})');path(g3,'M -14 -20 H 4 L 14 -10 V 18 Q 14 20 12 20 H -12 Q -14 20 -14 18 Z','url(#green)',H,1.4);path(g3,'M 4 -20 V -10 H 14',stroke='#177a46',w=1.5);l(g3,-8,0,8,0,'#166a3d',1.5);l(g3,-8,7,4,7,'#166a3d',1.5)
 dy=2*math.sin(T*t*2);g=node(s,'g',transform=f'translate(0 {dy})');path(g,'M 130 127 Q 130 118 139 118 H 161 L 174 130 H 220 Q 230 130 230 140 V 181 Q 230 190 220 190 H 140 Q 130 190 130 180 Z','url(#dark)',G,2);r(g,124,141,112,54,10,'url(#green)',H,1.5)
 for i in range(2):
  a=360*t+i*180;arc(g,180,167,14,a,a+120,'#105432',2.5);b=(a+120)*T/360;X=180+14*math.cos(b);Y=167+14*math.sin(b);path(g,f'M {X-5*math.cos(b)-4*math.sin(b)} {Y-5*math.sin(b)+4*math.cos(b)} L {X} {Y} L {X+4*math.cos(b)-4*math.sin(b)} {Y+4*math.sin(b)+4*math.cos(b)}',stroke='#105432',w=2.2)
 for i in range(3):
  u=(t*2+i/3)%1;v=math.sin(math.pi*u);star(s,130+i*48,110-7*v,.1+6*v,.8*v)
 return s
def clean(t):
 s,d=base();x=180;y=150
 for i in range(3):
  u=(t+i/3)%1;c(s,x,y,52+68*u,'none',G,1.4,math.sin(math.pi*u)*.4)
 for i in range(32):
  u=(t+i*.137)%1;a=i*2.39996+u*1.7;R=118-69*ease(u);X=x+R*math.cos(a);Y=y+R*math.sin(a);o=min(1,u*6,(1-u)*6)*.8
  if i%5==0:r(s,X-3,Y-3,6+3*(1-u),6+3*(1-u),2,G,'none',1,o*.65)
  else:c(s,X,Y,1.6+i%3*.65,G,'none',1,o)
 theta=-32*math.sin(T*t)
 for i in range(3):arc(s,180,114,91+i*8,62+theta,118+theta,G,4-i,.12+i*.07)
 g=node(s,'g',transform=f'rotate({theta} 180 114)');r(g,174,79,12,85,6,'url(#green)',H,1.2);path(g,'M 164 152 H 196 L 207 174 H 153 Z','url(#dark)',G,1.6);path(g,'M 153 174 H 207 L 219 205 Q 180 218 141 205 Z','url(#green)',H,1.5)
 for i in range(5):l(g,158+i*11,179,149+i*15.5,205,'#137743',1.8,.72)
 for i in range(6):
  u=(t*2+i/6)%1;a=math.pi*(.10+i*.16);R=60+u*35;v=math.sin(math.pi*u);star(s,x+R*math.cos(a),y+20+R*math.sin(a),.2+6*v,v*.9)
 return s
def analyze(t):
 s,d=base()
 for R in [78,114]:c(s,180,150,R,'none','#326346',1,.45)
 for i,(x,y) in enumerate([(62,90),(62,150),(62,210),(298,90),(298,150),(298,210)]):
  side=1 if x<180 else -1;endx=125 if side==1 else 235;endy=112+i%3*38;mid=x+side*35;path(s,f'M {x} {y} H {mid} L {endx} {endy}',stroke='#3e8256',w=1.6,o=.8);u=(t*2+i/6)%1;v=u*2;px=x+(mid-x)*v if v<1 else mid+(endx-mid)*(v-1);py=y if v<1 else y+(endy-y)*(v-1);c(s,px,py,6,G,'none',1,.18);c(s,px,py,3,H,'none',1,min(1,u*10,(1-u)*10));r(s,x-13,y-13,26,26,7,'url(#dark)',G,1,.95)
  for j in range(3):l(s,x-6,y-5+j*5,x+6-j%2*4,y-5+j*5,H,1.2,.65+.3*math.sin(T*t+i+j))
 r(s,118,89,124,122,22,'url(#dark)','#58a36f',1.5)
 for j in range(3):l(s,135,125+j*18,225,125+j*18,G,1,.17)
 for i in range(7):
  hh=19+43*(.5+.5*math.sin(T*t*2+i*.9));r(s,135+i*13,183-hh,8,hh,4,'url(#green)','none',1,.95)
 pts=[(135+i*15,117-9*math.sin(T*t+i*.88)) for i in range(7)];path(s,'M '+' L '.join(f'{x} {y}' for x,y in pts),stroke=H,w=1.6)
 for x,y in pts:c(s,x,y,1.7,H)
 return s
def button(t,press=False):
 s,d=base(180);v=.5-.5*math.cos(T*t)
 if press:
  keys=[(0,1),(.12,.94),(.25,.91),(.45,1.035),(.64,.99),(.82,1),(1,1)];sc=1
  for (a,A),(b,B) in zip(keys,keys[1:]):
   if a<=t<=b:sc=A+(B-A)*ease((t-a)/(b-a));break
  glow=math.sin(math.pi*min(1,t/.78))**2;dy=50*(1-sc)
 else:sc=1+.016*v;glow=.22+.4*v;dy=0
 w=236*sc;h=65*sc;x=180-w/2;y=90-h/2+dy
 for i in range(5):r(s,x-4-i*5,y-3-i*4,w+8+i*10,h+6+i*8,22+i*5,G,'none',1,glow*(.12-i*.018))
 if press:
  u=max(0,min(1,(t-.15)/.65));r(s,x-u*32,y-u*22,w+u*64,h+u*44,20+u*20,'none',H,2,math.sin(math.pi*u)*.75)
 r(s,x,y+5*sc,w,h,20*sc,'#128947','#37ca71',1);r(s,x,y,w,h,20*sc,'url(#button)',H,1.2);clip=node(d,'clipPath',id='clip');r(clip,x,y,w,h,20*sc,'white');g=node(s,'g',clip_path='url(#clip)');sx=x-70+(w+140)*t;path(g,f'M {sx} {y-5} H {sx+47} L {sx+7} {y+h+5} H {sx-40} Z','url(#shine)','none',0,.65 if not press else .75*glow);l(s,x+20,y+3,x+w-20,y+3,'#e1ffe8',1,.55)
 # The app provides the localized, accessible label and icon over this original background.
 return s
S={'scan':(scan,2.4),'recovery':(recover,3.2),'cleanup':(clean,2.4),'analysis':(analyze,2.4),'idle':(button,3.2),'press':(lambda t:button(t,True),.64)}
def animated(fn,dur,press):
 n=round(dur*25);frames=[fn(i/n) for i in range(n+1)];flat=[list(s.iter()) for s in frames];base=frames[0];repeat='1' if press else 'indefinite'
 for j,nd in enumerate(flat[0]):
  for k,v in list(nd.attrib.items()):
   vals=[row[j].attrib.get(k,v) for row in flat]
   if len(set(vals))==1:continue
   if k=='transform':node(nd,'animateTransform',attributeName=k,type=v.split('(')[0],values=';'.join(z.split('(',1)[1].rstrip(')') for z in vals),dur=f'{dur}s',repeatCount=repeat,fill='freeze')
   else:node(nd,'animate',attributeName=k,values=';'.join(vals),dur=f'{dur}s',repeatCount=repeat,fill='freeze')
 return base
def uri(s):
 return 'data:image/svg+xml;base64,'+base64.b64encode(E.tostring(s,encoding='utf-8',xml_declaration=True)).decode('ascii')
def generate():
 result={}
 for name,(fn,dur) in S.items():
  motion=animated(fn,dur,name=='press');still=fn(0)
  if name in ('idle','press'):
   for tree in (motion,still):tree.set('viewBox','30 30 300 120');tree.set('width','300');tree.set('height','120')
  assert any(x.tag.endswith('animate') or x.tag.endswith('animateTransform') for x in motion.iter())
  result[name]={'motion':uri(motion),'still':uri(still)}
 return result
if __name__=='__main__':
 html_path=pathlib.Path(__file__).with_name('index.html');html=html_path.read_text(encoding='utf-8')
 html,n=re.subn(r'/\* VECTOR_ASSETS_BEGIN \*/.*?/\* VECTOR_ASSETS_END \*/',lambda _: '/* VECTOR_ASSETS_BEGIN */'+json.dumps(generate(),separators=(',',':'))+'/* VECTOR_ASSETS_END */',html,flags=re.S)
 if n!=1:raise RuntimeError('Missing unique vector asset marker')
 html_path.write_text(html,encoding='utf-8');print('Embedded six SVG animations; reduced-motion stills included.')
