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
const jpg=[{...f('a','/storage/emulated/0/DCIM/14.JPG'),cleanupEligible:true},{...f('b','/storage/emulated/0/DCIM/14-Kopiuj(1).JPG'),cleanupEligible:true},f('c','/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/IMG.jpg')];
// The WhatsApp copy cannot be removed, so it is kept and the public duplicates go.
assert.equal(context.duplicateChoice(jpg).keeper.id,'c');
assert.equal(context.duplicateChoice(jpg).candidates.length,2);
assert.equal(context.duplicateChoice(jpg).protected.length,0);
assert.equal(context.keeperPath(jpg[2]),true);
assert.equal(context.keeperPath(f('t','/storage/emulated/0/Android/.Trash/IMG.jpg')),false);
assert.equal(context.keeperPath(f('d','/storage/emulated/0/Android/data/x/IMG.jpg')),false);
assert.equal(context.duplicateChoice([jpg[0],f('h','/storage/emulated/0/DCIM/.thumbnails/14.JPG')]).keeper.id,'a');
assert.equal(context.duplicateChoice([jpg[0],f('bt','/storage/emulated/0/Bluetooth/14.JPG')]).keeper.id,'bt');
assert.equal(context.duplicateChoice(jpg,'b').keeper.id,'b');
const apk=[f('a','Mytify-0.18.apk'),f('b','Mytify-0.21.apk'),f('c','Mytify-0.21 (1).apk'),f('d','Mytify-final.apk')];
const exe=[f('e','Mytify-0.20.exe'),f('f','Mytify-0.21.exe')];
assert.equal(context.productKey(apk),context.productKey(exe));
assert.equal(context.numericRecommendation(apk,[[apk[1],apk[2]]]).keeper.id,'b');
assert.equal(context.numericRecommendation(apk,[]).keeper.id,'b');
assert.equal(context.numericRecommendation(exe,[]).keeper.id,'f');

// Default plan keeps the newest version; old/revised markers order unnumbered revisions.
assert.equal(families('Raport.docx','Raport poprawiony.docx'),1);
assert.equal(context.numericRecommendation([f('o','Plan stary.docx',100,5),f('n','Plan.docx',100,1)],[]).keeper.id,'n');
assert.equal(context.numericRecommendation([f('o','Raport.docx',100,1),f('n','Raport poprawiony.docx',100,2)],[]).keeper.id,'n');
assert.equal(context.numericRecommendation([f('x','Notatki.txt',10,1),f('y','Notatki (1).txt',20,9)],[]).keeper.id,'y');
const numberedOld=f('v1','Oferta_v1.docx',100,1),numberedNew=f('v2','Oferta_v2.docx',100,5),plainOld=f('p0','Oferta.docx',100,0.5),plainNew=f('p9','Oferta.docx',100,9);
assert.ok(context.cleanupEstimates([[numberedOld,numberedNew,plainOld]],[],[],new Map(),new Map()).versionItems.has('p0'));
assert.ok(!context.cleanupEstimates([[numberedOld,numberedNew,plainNew]],[],[],new Map(),new Map()).versionItems.has('p9'));
const doc=[f('d1','Zanim_pozwole_ci_klamac_draft.docx',100,1),f('d2','Zanim_pozwole_ci_klamac_final.docx',200,3),f('d3','Zanim_pozwole_ci_klamac.docx',100,2)];
assert.equal(context.numericRecommendation(doc,[]).keeper.id,'d2');
const dust=[f('a','MLYN_ATARI_XE_V12_SPLASH_DUST-1.atr',100,2),f('b','MLYN_ATARI_XE_V12_SPLASH_DUST.atr',100,1)];
assert.equal(context.duplicateChoice(dust).keeper.id,'b');
const e=context.cleanupEstimates([doc],[[doc[0],doc[2]]],[],new Map(),new Map());
assert.equal(e.copies,100);
assert.equal(e.versions,100);
assert.equal(context.duplicateGroups([[f('a','Android/.Trash/photo.jpg',100),f('b','DCIM/photo.jpg',100)]]).length,0);

const downloads='/storage/emulated/0/Download/';
const builds=['0.3.0','0.9.9','0.9.16','0.9.17','0.9.38','0.9.42'].map((v,i)=>[
 f('r'+i,downloads+'Myhrome/Myhrome-'+v+'-arm64.apk',100+i,100-i),
 f('c'+i,downloads+'Myhrome-'+v+'-arm64 (26).apk',100+i,200-i)
]);
const generic=f('plain',downloads+'Myhrome.apk',75,999);
const files=[generic,...builds.flat()];
const [family]=context.versionFamilies(files,builds);
assert.equal(family.length,files.length);
assert.equal(context.numericRecommendation(family,builds).keeper.id,'r5');
const savings=context.cleanupEstimates([family],builds,[],new Map(),new Map());
assert.equal(savings.copies,615);
assert.equal(savings.versions,510);
assert.ok(!savings.versionItems.has('plain'));
assert.equal(new Set([...savings.copyItems.keys(),...savings.versionItems.keys()]).size,11);
const x64=f('x','Myhrome-0.8.0-x86_64.apk');
const split=context.versionFamilies([...files,x64,f('y','Myhrome-0.9.0-amd64.apk')],builds);
assert.equal(split.length,2);
assert.ok(split.every(g=>!g.includes(generic)));
assert.equal(families('App-1.0-arm64.apk','App-2.0-x64.apk'),0);
assert.equal(families('Plan-2025.10.11.pdf','Plan-2025.10.12.pdf'),0);
assert.equal(families('Księga 1.2.docx','Księga 1.12.docx'),1);
assert.equal(families('Umowa-v2.docx','Umowa-v3.pdf'),0);
const roadmap=['Plan_v2-rc10.docx','Plan_v2-final.docx','Plan_v3-beta1.docx'].map((path,i)=>f(i,path,30,10-i));
assert.equal(context.numericRecommendation(roadmap,[]).keeper.id,2);
assert.equal(context.numericRecommendation(roadmap.slice(0,2),[]).keeper.id,1);
const notes=[f('a','Docs/Oferta.docx',20),f('b','Docs/Oferta (1).docx',30,2)];
assert.equal(context.versionFamilies(notes).length,1);
assert.equal(context.versionFamilies([notes[0],{...notes[1],path:'Other/Oferta (1).docx'}]).length,0);
const archive=(id,path,code,abis='arm64-v8a',pkg='dev.example.app')=>({...f(id,path),apk:{id:pkg,code,name:'1.0',abis}});
const apks=[archive('old','Myhrome-9.9-arm64.apk','9'),archive('current','download.apk','10'),archive('other','Myhrome.apk','11','x86'),archive('impostor','Myhrome-v3.apk','3','arm64-v8a','dev.other')];
const manifests=context.versionFamilies(apks);
assert.equal(manifests.length,1);
assert.equal(manifests[0].length,2);
assert.equal(context.numericRecommendation(manifests[0],[]).keeper.id,'current');
assert.equal(families('KlientA/Umowa_v1.pdf','KlientB/Umowa_v2.pdf'),0);

assert.equal(context.plannedDeleteBytes([{f:{size:900000000}}],[{f:{size:11100000000},mode:'move'}]),900000000);
assert.equal(context.plannedDeleteBytes([{f:{size:900000000}}],[{f:{size:11100000000},mode:'delete'}]),12000000000);

assert.equal(context.plannedDeleteBytes([{f:{size:900}}],[{f:{size:10800},mode:'delete'}],[{size:300}]),12000);

assert.equal(context.partialDownload({path:'Download/movie.mp4.crdownload'}),true);
assert.equal(context.partialDownload({path:'Download/notes.tmp'}),false);
assert.equal(context.duplicateGroups([[f('tmp','Download/file.crdownload'),f('ok','Download/file.mp4')]]).length,0);
assert.equal(context.plannedDeleteBytes([],[],[],[{size:512}]),512);

assert.deepEqual(Array.from(context.wipePatterns('three',1)),['zero','one','random']);
assert.equal(context.wipePatterns('seven',1).length,7);
assert.deepEqual(Array.from(context.wipePatterns('custom',3,['alt55','altaa'])),['alt55','altaa','random']);

vm.runInContext("disabledCleanupCategories.add('trash')",context);
assert.equal(context.androidTrashPlan([{id:'x',size:10,deletable:true}]).length,0);
vm.runInContext("disabledCleanupCategories.clear()",context);
assert.equal(context.androidTrashPlan([{id:'x',size:10,deletable:true}]).length,1);

// Tile states describe the current logical pass; no green until the full hash matches.
const tiles={requestedBytes:1000,passes:2,verify:true,pass:1,written:600,read:0,completed:0,verified:0};
assert.equal(context.wipeTileState(tiles,100).written,60);
assert.equal(context.wipeTileState({...tiles,written:1000,read:1000},100).verified,0);
assert.equal(context.wipeTileState({...tiles,written:1000,read:1000,completed:1,verified:1},100).verified,100);
assert.equal(context.wipeTileState({...tiles,pass:2,written:1250,read:1000,completed:1,verified:1},100).written,25);
assert.equal(context.wipeTileState({...tiles,pass:2,written:1250,read:1000,completed:1,verified:1},100).read,0);
assert.equal(context.wipeTileState({...tiles,verify:false,written:1000,completed:1},100).verified,0);
assert.equal(context.wipeTileState({},100).written,0);

const safeOld={id:'a',path:downloads+'Story-v1.txt',size:10,cleanupEligible:true,versionKey:'story',versionNumber:'1'},safeNew={...safeOld,id:'b',path:downloads+'Story-v2.txt',versionNumber:'2'};
assert.equal(context.canQueueVersion(safeOld,safeNew),true);
assert.equal(context.canQueueVersion({...safeOld,versionKey:'other'},safeNew),false);
assert.equal(context.canQueueVersion({...safeOld,cleanupEligible:false},safeNew),false);
assert.equal(context.canQueueVersion({...safeOld,versionNumber:'2'},safeNew),false);
const famOld={id:'c',path:downloads+'Plan.docx',size:10,cleanupEligible:true,familyKey:'docx|plan'},famNew={...famOld,id:'d',path:downloads+'Plan poprawiony.docx'};
assert.equal(context.canQueueVersion(famOld,famNew),true);
assert.equal(context.canQueueVersion({...famOld,familyKey:'docx|inny'},famNew),false);

// Large duplicate groups use one filename parse per item and a linear keeper selection.
const largeCopies=Array.from({length:12000},(_,i)=>f(String(i),i?'Download/folder-'+i+'/asset (1).zip':'Download/asset.zip',100,1));
assert.equal(context.duplicateChoice(largeCopies).keeper.id,'0');
assert.equal(context.duplicateChoice(largeCopies,'10').keeper.id,'10');

const now=1700000000000,day=86400000;
assert.equal(context.cleanupFreshness([],now).fresh,false);
assert.equal(context.cleanupFreshness([{kind:'cleanup',at:now-day,status:'ok'}],now).fresh,true);
assert.equal(context.cleanupFreshness([{kind:'cleanup',at:now-7*day,status:'ok'}],now).fresh,false);
assert.equal(context.cleanupFreshness([{kind:'cleanup',at:now-day,status:'ok'},{kind:'cleanup',at:now,status:'partial'}],now).fresh,false);
assert.equal(context.cleanupFreshness([{kind:'scan',at:now,status:'ok'}],now).fresh,false);

const sampledVersions=[{...f('sa','Download/Report.docx'),sampleHash:'one'},{...f('sb','Download/Report (1).docx'),sampleHash:'two'}];
assert.equal(context.versionFamilies(sampledVersions).length,1);
