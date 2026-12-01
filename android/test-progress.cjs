// Validate the same progress labels rendered by Android WebView.
const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const html=fs.readFileSync('app/index.html','utf8'),code=html.split('<script>')[1].split('</script>')[0].replace(/render\(\);\s*$/,'');
const nodes=new Map(['progress','phase','counter','eta','current'].map(id=>[id,{removeAttribute(k){delete this[k]}}]));
const context={window:{MyleanerAndroid:{}},document:{getElementById:id=>nodes.get(id),body:{classList:{add(){}}}},Intl};
vm.runInNewContext(code,context);
const show=context.window.scanProgress;
show({phase:'Wyszukiwanie plików',files:23,folders:4,budget:0,eta:-1,path:'/storage/Download'});
assert.match(nodes.get('counter').textContent,/23 plików/);
assert.equal(nodes.get('progress').value,undefined);
show({phase:'Odczytywanie plików',checked:2,count:8,budget:1024,done:512,eta:68,path:'/storage/test.bin'});
assert.equal(nodes.get('progress').value,512);
assert.match(nodes.get('counter').textContent,/50%/);
assert.equal(nodes.get('eta').textContent,'Pozostało około 1 min 8 s');
assert.equal(nodes.get('current').textContent,'/storage/test.bin');
assert.equal(html.includes('Less clutter.'),false);

function families(...paths){return context.versionFamilies(paths.map(path=>({path}))).length;}
assert.equal(families('DCIM/Camera/20251201_113650.jpg','DCIM/Camera/20251201_203552.jpg'),0);
for(const ext of ['jpg','jpeg','heic','nef','dng','mp4','mov','webm','mkv','mp3']){
 assert.equal(families('Album.'+ext,'Album_v2.'+ext,'Album_final.'+ext),0);
}
assert.equal(families('Faktura_123.pdf','Faktura_124.pdf'),0);
assert.equal(families('Dokumenty/Umowa_v2.docx','Pobrane/Umowa_v2.docx'),0);
assert.equal(families('Umowa.docx','Umowa_v2.docx'),1);
assert.equal(families('Mytify_0.7_source.zip','Mytify_1.0_source.zip'),1);

for(const [a,b] of [
 ['Umowa_wersja 2_RC1 (1).docx','Umowa_wersja 2_ostateczna.docx'],
 ['Plan_v2-rc.1.zip','Plan_v2-final (1) (2).zip'],
 ['Étude version 2 brouillon.docx','Étude version 2 définitive.docx'],
 ['Bericht Version 2 Entwurf.xlsx','Bericht Version 2 Endfassung.xlsx'],
 ['Oferta versión ٢ borrador.pdf','Oferta versión ٢ definitiva.pdf'],
 ['Проект версия 2 черновик.docx','Проект версия 2 финальная.docx'],
 ['文書_版本2_草稿.pdf','文書_版本2_最終版.pdf']
])assert.equal(families(a,b),1,a);
for(const name of ['Umowa (1).docx','Umowa(2).docx','Umowa (1) (2).docx','Copy of Umowa.docx','Umowa - Kopia.docx','Umowa - Copie.docx','Copia de Umowa.docx']){
 assert.equal(context.namedFile(name).key,'umowa.docx',name);
 assert.equal(families('Umowa.docx',name),0);
}
assert.equal(families('Umowa_v2.docx','Umowa_v2 (1).docx'),0);
assert.equal(families('foto_final.jpg','foto_RC1 (1).jpg'),0);
const original={id:'a',path:'Umowa.docx'}, numbered={id:'b',path:'Umowa (1).docx'};
assert.equal(context.nameMatches([original,numbered],[]).length,1);
assert.equal(context.nameMatches([original,numbered],[[original,numbered]]).length,0);

const f=(id,path,size=100,time=1)=>({id,path,size,time});
assert.equal(context.duplicateGroups([[f('a','i.html',0),f('b','Movies/.thumbnails/.nomedia',0)]]).length,0);
const jpg=[f('a','/storage/emulated/0/DCIM/14.JPG'),f('b','/storage/emulated/0/DCIM/14-Kopiuj(1).JPG'),f('c','/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/IMG.jpg')];
assert.equal(context.duplicateChoice(jpg).keeper.id,'a');
assert.equal(context.duplicateChoice(jpg).candidates.length,2);
assert.equal(context.duplicateChoice(jpg).protected.length,1);
assert.equal(context.duplicateChoice(jpg,'b').keeper.id,'b');
const apk=[f('a','Mytify-0.18.apk'),f('b','Mytify-0.21.apk'),f('c','Mytify-0.21 (1).apk'),f('d','Mytify-final.apk')];
const exe=[f('e','Mytify-0.20.exe'),f('f','Mytify-0.21.exe')];
assert.equal(context.productKey(apk),context.productKey(exe));
assert.equal(context.numericRecommendation(apk,[[apk[1],apk[2]]]).keeper.id,'b');
assert.equal(context.numericRecommendation(apk,[]).keeper,null);
assert.equal(context.numericRecommendation(exe,[]).keeper.id,'f');

const doc=[f('d1','Zanim_pozwole_ci_klamac_draft.docx',100,1),f('d2','Zanim_pozwole_ci_klamac_final.docx',200,3),f('d3','Zanim_pozwole_ci_klamac.docx',100,2)];
assert.equal(context.numericRecommendation(doc,[]).keeper.id,'d2');
const dust=[f('a','MLYN_ATARI_XE_V12_SPLASH_DUST-1.atr',100,2),f('b','MLYN_ATARI_XE_V12_SPLASH_DUST.atr',100,1)];
assert.equal(context.duplicateChoice(dust).keeper.id,'b');
const e=context.cleanupEstimates([doc],[[doc[0],doc[2]]],[],new Map(),new Map());
assert.equal(e.versions+e.copies,100);
assert.equal(context.duplicateGroups([[f('a','Android/.Trash/photo.jpg',100),f('b','DCIM/photo.jpg',100)]]).length,0);
