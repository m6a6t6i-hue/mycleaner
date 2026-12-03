const fs=require('node:fs');
const assert=require('node:assert/strict');
const {chromium}=require('playwright-core');
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true,args:['--no-sandbox']});
 try{
 fs.mkdirSync('screens',{recursive:true});
 for(const [name,width,height] of [['Android',390,844],['Windows',1280,800]]){
  const mobile=name==='Android';
  const page=await browser.newPage({viewport:{width,height},deviceScaleFactor:1});
  const errors=[];page.on('pageerror',err=>errors.push(err.message));
  await page.addInitScript(({mobile})=>{
    let history='[]',lang='pl',rules='[]';const send=m=>setTimeout(()=>window.receive({n:m.n,value:m.op==='systemMetrics'?{cpu:22,gpu:35,ramTotal:16e9,ramFree:8e9,volumes:[{name:'Test',total:256e9,free:91e9}]}:m.op==='screenshotsList'?{rows:[]}:m.op==='scanCacheStatus'?{available:false}:m.op==='checkUpdate'?{version:'0.5.7'}:m.op==='riskGet'?sessionStorage.getItem('riskAccepted')==='yes':m.op==='riskAccept'?(sessionStorage.setItem('riskAccepted','yes'),true):m.op==='languageGet'?lang:m.op==='languageSet'?(lang=m.args[0],true):m.op==='versionReview'?'review-token':m.op==='scanRulesGet'?rules:m.op==='scanRulesSet'?(rules=m.args[0],true):m.op==='historyGet'?history:m.op==='historySet'?(history=m.args[0],true):m.op==='wipeCapacity'?{label:'Test disk',free:10*1048576,reserve:2*1048576}:m.op==='diskHealth'?{physical:mobile?[]:[{name:'Test SSD',size:256e9,media:'SSD',bus:'NVMe',health:'Healthy',operational:'OK',counters:true,temperature:42,wear:0,hours:123,readErrors:'0',writeErrors:null}],volumes:[{name:'Test volume',state:'mounted',total:256e9,free:91e9,removable:false}],at:1700000000000,source:'Fixture'}:m.op==='capacity'?{label:mobile?'Pamięć telefonu':'Dysk C:',total:256e9,free:91e9}:m.op==='trashList'?{rows:[{name:'deleted.txt',path:'Trash/deleted.txt',size:2000,id:'trash-1',deletable:true}],scope:'Kosz testowy'}:m.op==='windowsCleanup'?{bytes:10,binEstimate:0,freeBefore:100,freeAfter:110,copies:0,copyTotal:0,versions:1,versionTotal:1,temporary:0,temporaryTotal:0,trash:0,trashTotal:0,skipped:0,failed:[],partial:false,cancelled:false}:m.op==='view'?true:m.op==='equal'?false:m.op==='document'||m.op==='preview'?'Wspólny początek\n'.repeat(400)+(m.args[0]==='c'?'Cena 100 zł':'Cena 150 zł')+'\nBez zmian w środku\n'+(m.args[0]==='c'?'Termin: maj':'Termin: lipiec')+'\nWspólny koniec':[]}),1);
    if(mobile)window.MyleanerAndroid={send:raw=>send(JSON.parse(raw))};
    else window.chrome.webview={addEventListener(){},postMessage:send};
  },{mobile});
  await page.goto('file://'+process.cwd()+'/app/index.html');
  assert.equal(await page.evaluate(()=>Object.keys(VECTOR_ASSETS).length),6);
  assert.deepEqual(await page.evaluate(()=>{const host=document.createElement('div'),v=operationVisual(host,'scan');updateActivity(v,.5,{phase:'Porównywanie kopii'});return [v.querySelector('.activity-art').dataset.vector,v.querySelector('.operation-percent').textContent]}),['analysis','50%']);
  await page.getByRole('heading',{name:"UWAGA — RYZYKO TRWAŁEJ UTRATY DANYCH"}).waitFor();
  assert.equal(await page.locator('.tool-tile').count(),0);
  assert.ok(await page.getByRole('button',{name:'Akceptuję i kontynuuję'}).isDisabled());
  await page.keyboard.press('Escape');assert.ok(await page.locator('#dialog').isVisible());
  await page.getByRole('checkbox',{name:'Przeczytałem ostrzeżenie i rozumiem ryzyko.'}).check();
  await page.getByRole('button',{name:'Akceptuję i kontynuuję'}).click();
  await page.getByText('91 GB',{exact:true}).waitFor();
  await page.reload();await page.getByText('91 GB',{exact:true}).waitFor();
  assert.equal(await page.locator('.tool-tile').count(),4);await page.locator('.cleanup-orb.due').waitFor();const orb=await page.locator('.cleanup-orb').boundingBox();assert.ok(Math.abs(orb.width-orb.height)<1&&orb.width>=150,'Cleanup must be a large circle');await page.evaluate(()=>{const b=document.querySelector('.cleanup-orb'),art=b.nextElementSibling,ring=art.querySelector('.orb-ring'),surface=art.querySelector('.orb-surface');if(art.getAttribute('aria-hidden')!=='true'||getComputedStyle(art).pointerEvents!=='none'||!ring||!surface||!art.querySelector('.orb-ripple')||b.querySelector('.orb-ring'))throw Error('Missing orb vector layers');const css=getComputedStyle(b);if(css.backgroundImage!=='none'||css.borderRadius!=='50%')throw Error('Orb must be flat and round');if(getComputedStyle(ring).animationName!=='cleanup-ring'||getComputedStyle(art,'::before').animationName!=='none'||getComputedStyle(surface,'::after').animationName!=='none')throw Error('Idle motion missing in due state');b.classList.add('orb-pressed');if(getComputedStyle(art.querySelector('.orb-ripple')).animationName!=='cleanup-press')throw Error('Press animation missing');b.classList.remove('orb-pressed');});await page.emulateMedia({reducedMotion:'reduce'});assert.equal(await page.locator('.orb-ring').evaluate(e=>getComputedStyle(e).animationName),'none');await page.emulateMedia({reducedMotion:'no-preference'});assert.equal(await page.locator('.system-dashboard').count(),0,'Telemetry belongs in diagnostics');
  await page.waitForFunction(()=>{const i=document.querySelector('.brand-icon');return i?.complete&&i.naturalWidth===96});
  assert.equal(await page.locator('#nav,.scan-action,.results-grid').count(),0);assert.equal(await page.locator('#desktopNav').count(),mobile?0:1);
  assert.equal(await page.locator('#homeBack').isVisible(),false);
  await page.locator('#preferences summary').click();await page.locator('#warningLink').click();await page.getByRole('dialog').getByRole('button',{name:'Zamknij',exact:true}).click();
  await page.locator('#preferences summary').click();await page.locator('#themePicker').selectOption('dark');assert.equal(await page.locator('html').getAttribute('data-theme'),'dark');
  await page.screenshot({path:'screens/'+name+'-dark.png'});
  await page.locator('#themePicker').selectOption('light');assert.equal(await page.locator('html').getAttribute('data-theme'),'light');
  await page.locator('#preferences summary').click();await page.screenshot({path:'screens/'+name+'-przeglad.png'});assert.equal(await page.locator('.hero-ring').count(),0);assert.equal(await page.locator('.cleanup-orb').count(),1);
  if(!mobile){const counter=await page.evaluate(()=>{const a={id:'a',path:'Myleaner-Windows-x64.exe',size:10,time:1,hash:'old',cleanupEligible:true,zoneHash:'z'},b={id:'b',path:'Myleaner-Windows-x64 (1).exe',size:10,time:2,hash:'new',cleanupEligible:true,zoneHash:'z'},c={...b,id:'c',path:'Myleaner-Windows-x64 (2).exe',time:3},d={...b,id:'d',path:'Other (1).exe'};const groups=versionFamilies([a,b,c,d],[[b,c]]);return [groups.length,groups[0].length,numericRecommendation(groups[0],[[b,c]]).keeper.id,canQueueVersion(a,b),canQueueVersion(b,c),canQueueVersion(a,d)]});assert.deepEqual(counter,[1,3,'c',true,false,false]);}
  await page.evaluate(()=>{window.originalHomeRpc=rpc;window.homeScanCalls=[];rpc=async(op,...args)=>{if(op==='scan'){window.homeScanCalls.push(args[0]);return null}return window.originalHomeRpc(op,...args)}});
  await page.locator('.tool-grid').getByRole('button',{name:/Sprzątanie/}).click();
  await page.waitForFunction(()=>window.homeScanCalls.length===1&&!locked);assert.deepEqual(await page.evaluate(()=>window.homeScanCalls),['incremental']);await page.evaluate(()=>{rpc=window.originalHomeRpc});
  assert.equal(await page.locator('.tool-grid').count(),0);
  assert.equal(await page.evaluate(()=>historyStatus({kind:'scan',status:'partial',count:18803})),'skipped');assert.equal(await page.evaluate(()=>historyStatus({kind:'scan',status:'error',count:0})),'error');assert.equal(await page.evaluate(()=>historyStatus({kind:'cleanup',status:'partial',count:2})),'partial');await page.evaluate(()=>showScanRules());await page.getByLabel('Ścieżka',{exact:true}).fill(mobile?'/storage/emulated/0/Documents/Protected':'C:/Users/Test/Documents/Protected');await page.getByRole('button',{name:'Dodaj wykluczenie',exact:true}).click();await page.getByRole('button',{name:'Usuń',exact:true}).waitFor();await page.getByRole('button',{name:'Usuń',exact:true}).click();await page.getByText('Brak wykluczeń.',{exact:true}).waitFor();await page.getByRole('dialog').getByRole('button',{name:'Zamknij',exact:true}).click();await page.evaluate(()=>jump('Sprzątanie'));await page.getByRole('button',{name:mobile?'Rozpocznij skanowanie':'Wybierz dysk lub folder',exact:true}).waitFor();assert.equal(await page.getByRole('button',{name:'Skanuj od nowa',exact:true}).count(),0);
  await page.evaluate(()=>{window.originalCacheRpc=rpc;rpc=async(op,...args)=>op==='scanCacheStatus'?{available:true}:window.originalCacheRpc(op,...args);render()});await page.getByRole('button',{name:mobile?'Skanuj':'Wybierz dysk lub folder',exact:true}).waitFor();await page.getByRole('button',{name:'Skanuj od nowa',exact:true}).waitFor();
  await page.evaluate(()=>{rpc=window.originalCacheRpc;render()});
  await page.evaluate(()=>{setLocked(true);progressPanel();window.scanProgress({phase:'Odczytywanie plików',path:'test.bin',checked:3,count:10,budget:10,done:3.5});document.querySelector('.scan-details').open=true;});assert.equal(await page.locator('#preferences').isVisible(),false);assert.equal(await page.locator('#homeBack').isVisible(),false);assert.equal(await page.locator('#progress').evaluate(p=>p.value/p.max),.35);assert.equal(await page.locator('.scan-stages .active').textContent(),'Odczyt');assert.ok(await page.locator('#counter').textContent().then(s=>s.includes('35%')));await page.screenshot({path:'screens/'+name+'-scan-progress.png'});await page.evaluate(()=>{clearInterval(scanTimer);setLocked(false);render()});assert.equal(await page.locator('#preferences').isVisible(),true);
  assert.equal(await page.locator('.tool-grid').count(),0);
  await page.evaluate(()=>{
    const file=(id,path,size,eligible=false)=>({id,path,size,time:1700000000000,eligible,cleanupEligible:true});
    const a=file('a',android?'/storage/emulated/0/Documents/Umowa.pdf':'Umowa.pdf',3400000),b=file('b',android?'/storage/emulated/0/Documents/Umowa (1).pdf':'Umowa (1).pdf',3400000,true),c=file('c','Umowa_rc3.docx',91000000),d=file('d','Umowa_final.docx',124000000);
    state={root:'Pobrane',files:[a,b,c,d],skipped:0};duplicates=[[a,b]];families=[[c,d]];if(!android)chosen.set('b','a');render();
  });
  await page.getByRole('button',{name:'Kopie',exact:true}).waitFor();
  if(!mobile){const result=await page.evaluate(async()=>{const saved=rpc;let calls=0;try{rpc=async(op,...args)=>{if(op==='trashList'){if(++calls===1)throw Error('Operacja w toku.');return {rows:[]}}return saved(op,...args)};const result=await readTrashWithRetry(trashEpoch,state);return [calls,result.rows.length]}finally{rpc=saved}});assert.deepEqual(result,[2,0]);}
  if(!mobile){const r=await page.evaluate(async()=>{const saved=rpc,prev=tab;try{let info={configured:true,deepConfigured:true,drives:[{id:'C',label:'C:\\ · NTFS',total:1e12}],elevated:false};rpc=async(op,...a)=>{if(op==='recoveryInfo')return info;if(op==='recoveryScan')throw Error('Skan nieudany. Sprawdź dostęp administratora lub typ obrazu: Error opening image file (raw_open: file "\\\\.\\C:" - access denied)');return saved(op,...a)};tab='Odzyskiwanie plików';by('body').replaceChildren();await recoveryOverview();const admin=[...document.querySelectorAll('#body h2')].some(h=>h.textContent==='Odzyskiwanie wymaga uprawnień administratora');info={...info,elevated:true};by('body').replaceChildren();await recoveryOverview();const scanBtn=()=>[...document.querySelectorAll('#body button')].find(b=>b.textContent==='Skanuj usunięte pliki');for(let i=0;i<2;i++){scanBtn().click();await new Promise(r=>setTimeout(r,150))}const warns=[...document.querySelectorAll('#body p')].filter(p=>p.textContent==='Brak dostępu do dysku. Uruchom Mylean jako administrator.').length;return {admin,warns}}finally{rpc=saved;tab=prev;render()}});assert.deepEqual(r,{admin:true,warns:1})}
  await page.getByText('Wybrano: 0 / 1',{exact:true}).waitFor();assert.equal(await page.getByRole('checkbox',{name:'Uwzględnij kategorię: Kosz',exact:true}).isChecked(),false);await page.getByRole('checkbox',{name:'Uwzględnij kategorię: Kosz',exact:true}).check();await page.getByText('Wybrano: 1 / 1',{exact:true}).waitFor();
  if(mobile){
    assert.equal(await page.locator('body>.sticky-actions').count(),1);
    const separate=await page.evaluate(()=>document.querySelector('main').getBoundingClientRect().bottom<=document.querySelector('body>.sticky-actions').getBoundingClientRect().top+1);
    assert.ok(separate,'mobile cleanup footer must not overlay scrolling content');
  }
  assert.equal(await page.locator('.section-toggle').count(),4);
  assert.equal(await page.locator('.result-total .cleanup-chart').count(),0,'Unlabelled cleanup chart must not return');
  assert.equal(await page.locator('[data-section=copies] .gain b').textContent(),'3,4 MB');
  assert.equal(await page.locator('[data-section=trash] .gain b').textContent(),'2 KB');
  assert.equal(await page.locator('[data-section=trash] .gain small').isVisible(),false);
  assert.equal(await page.locator('.result-total h2').textContent(),'3,4 MB');
  await page.getByRole('checkbox',{name:'Uwzględnij kategorię: Kopie',exact:true}).uncheck();
  await page.waitForFunction(()=>document.querySelector('.result-total h2')?.textContent==='2 KB');
  assert.equal(await page.evaluate(()=>androidCopyPlan(cleanupEstimates(families,duplicates,trashRows)).length),0);
  await page.getByRole('checkbox',{name:'Uwzględnij kategorię: Kopie',exact:true}).check();
  await page.waitForFunction(()=>document.querySelector('.result-total h2')?.textContent==='3,4 MB');
  await page.getByRole('checkbox',{name:'Uwzględnij kategorię: Kosz',exact:true}).uncheck();
  assert.equal(await page.evaluate(()=>androidTrashPlan(trashRows).length),0);
  await page.getByRole('checkbox',{name:'Uwzględnij kategorię: Kosz',exact:true}).check();
  assert.equal(await page.locator('.result-total h2').textContent(),'3,4 MB');
  assert.equal(await page.evaluate(()=>{const rows=[{id:'a',path:'/trash/a',size:1400000000,deletable:true},{id:'b',path:'/trash/b',size:143500000,deletable:true},{id:'alias',path:'/trash/b',size:143500000,deletable:true}];return trashBytes(androidTrashPlan(rows))}),1543500000);
  assert.equal(await page.locator('.section-list:visible').count(),0);
  await page.getByRole('button',{name:'Kopie',exact:true}).click();
  await page.getByRole('button',{name:/Zobacz wszystkie kopie/}).waitFor();assert.ok(await page.locator('.copy-group-row input[type=checkbox]').first().isChecked());
  await page.screenshot({path:'screens/'+name+'-sprzatanie.png'});
  await page.getByRole('button',{name:/Zobacz wszystkie kopie/}).click();
  await page.locator('.location').first().waitFor();assert.equal(await page.locator('.location').count(),2);assert.equal(await page.locator('.group-summary').count(),1);assert.equal(await page.locator('.decision-chip.keep').count(),1);
  assert.equal(await page.locator('body>.sticky-actions').count(),0);
  await page.screenshot({path:'screens/'+name+'-kopie.png'});
  assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'layout exceeds '+name+' viewport');
  if(!mobile){
    await page.getByRole('button',{name:'Nie usuwaj',exact:true}).click();
    await page.getByRole('button',{name:'Przywróć rekomendację',exact:true}).click();
  }
  await page.locator('#homeBack').click();
  await page.getByRole('button',{name:'Wersje',exact:true}).click();
  await page.getByRole('button',{name:/Zobacz wszystkie wersje/}).click();
  await page.getByRole('combobox',{name:'Sortowanie'}).selectOption('size');
  await page.getByRole('checkbox',{name:'Porównaj Umowa_rc3.docx',exact:true}).check();
  await page.getByRole('checkbox',{name:'Porównaj Umowa_final.docx',exact:true}).check();
  await page.getByRole('button',{name:'Porównaj wybrane (2/2)',exact:true}).click();
  await page.getByText('Zmiana 1 z 2').waitFor();assert.equal(await page.locator('.compare-side').count(),2);assert.equal(await page.locator('.diff-pair .excerpt').count(),2);
  await page.getByRole('button',{name:'Następna zmiana ›'}).click();
  await page.getByText('Zmiana 2 z 2').waitFor();
  assert.equal(await page.getByRole('dialog').getByText('Wspólny początek',{exact:true}).count(),0);
  await page.screenshot({path:'screens/'+name+'-zmiany.png'});
  await page.getByRole('button',{name:'Zamknij',exact:true}).click();
  await page.getByRole('button',{name:'Wskaż do zachowania',exact:true}).first().click();
  await page.getByText('Wybrana wersja do zachowania',{exact:true}).waitFor();
  await page.screenshot({path:'screens/'+name+'-decyzja.png'});
  await page.locator('#homeBack').click();
  await page.locator('#homeBack').click();
  await page.locator('.tool-grid').getByRole('button',{name:/Stan dysku/}).click();
  await page.getByRole('heading',{name:'Mapa zajętości'}).waitFor();await page.getByRole('heading',{name:'Diagnostyka nośnika'}).waitFor();assert.equal(await page.locator('.category-ring').count(),0);assert.equal(await page.getByRole('combobox',{name:'Widok mapy'}).inputValue(),'types');await page.locator('.largest-card').last().getByRole('searchbox').fill('Umowa_final');assert.equal(await page.locator('.largest-card').last().locator('.large-file').count(),1);await page.locator('.largest-card').last().getByRole('searchbox').fill('');await page.locator('.largest-card').last().locator('.large-file').first().click();await page.getByRole('heading',{name:'Szczegóły pliku',exact:true}).waitFor();if(!mobile){assert.ok(await page.locator('.file-inspector').last().isVisible());await page.locator('.file-inspector').last().getByRole('button',{name:'Otwórz szczegóły',exact:true}).click()}await page.getByRole('dialog').getByRole('button',{name:'Zamknij',exact:true}).click();
  await page.getByRole('button',{name:'Sprawdź kondycję'}).click();
  await page.getByText('Test volume',{exact:true}).waitFor();
  if(!mobile){await page.getByText('42 °C',{exact:true}).waitFor();await page.getByText('0%',{exact:true}).waitFor();assert.ok(await page.getByText('Brak danych',{exact:true}).count()>0)}else assert.equal(await page.getByText('42 °C',{exact:true}).count(),0);
  await page.getByRole('button',{name:'Odśwież parametry'}).waitFor();
  await page.getByRole('combobox',{name:'Rozmiar testu'}).selectOption('64');
  await page.getByRole('button',{name:'Uruchom benchmark'}).click();
  await page.getByRole('dialog').getByText(/64 MiB/).waitFor();
  await page.getByRole('dialog').getByRole('button',{name:'Zamknij',exact:true}).click();
  const sizes=await page.evaluate(()=>{const t=diskTree([{path:'/root/Music/A/a.mp3',size:30},{path:'/root/Music/b.mp3',size:20},{path:'/root/Pictures/c.jpg',size:50}],'/root');const w=diskTree([{path:'C:\\Users\\Test\\Music\\a.mp3',size:7}],'c:\\users\\test');return [t.size,t.dirs.get('Music').size,t.dirs.get('Music').dirs.get('A').size,w.dirs.get('music').size]});
  assert.deepEqual(sizes,[100,50,30,7]);
  const volumeTest=await page.evaluate(()=>{const files=[{path:'/storage/emulated/0/DCIM/Camera/a.jpg',size:67},{path:'/storage/emulated/0/Download/b.zip',size:12},{path:'/storage/emulated/0/Pictures/c.jpg',size:9},{path:'/storage/ABCD-1234/DCIM/d.jpg',size:20},{path:'/storage/ABCD-1234/root.txt',size:5}];const v=androidDiskVolumes(files,[{path:'/storage/ABCD-1234',primary:false},{path:'/storage/emulated/0',primary:true}]);const old=androidDiskVolumes(files,[]);return [v.length,v[0].size,[...v[0].dirs.keys()],v[1].size,v[1].files.length,old[0].size,old[1].size]});
  assert.deepEqual(volumeTest,[2,88,['DCIM','Download','Pictures'],25,1,88,25]);
  if(mobile){await page.evaluate(()=>{window.mapFixture=state;state={...state,root:'Pamięć urządzenia',volumes:[{path:'/storage/emulated/0',primary:true}],files:[{id:'map-1',path:'/storage/emulated/0/DCIM/Camera/a.jpg',size:67},{id:'map-2',path:'/storage/emulated/0/Download/b.zip',size:12}]};jump('Stan dysku')});await page.getByRole('combobox',{name:'Widok mapy'}).selectOption('folders');await page.locator('.disk-map').getByRole('button',{name:/^DCIM ·/}).waitFor();assert.equal(await page.locator('.disk-map').getByRole('button',{name:/^storage ·/}).count(),0);await page.locator('.disk-map').getByRole('button',{name:/^DCIM ·/}).click();await page.locator('.disk-crumb').getByText('DCIM',{exact:true}).waitFor();await page.getByRole('button',{name:'Folder wyżej',exact:true}).click();await page.locator('.disk-map').getByRole('button',{name:/^Download ·/}).waitFor();await page.evaluate(()=>{state=window.mapFixture;jump('Stan dysku')})}

  await page.evaluate(async()=>{await recordHistory('scan',100,3);jump('Stan dysku')});
  await page.getByRole('heading',{name:'Historia operacji'}).waitFor();
  await page.getByText('Analiza zawartości',{exact:true}).waitFor();
  await page.getByRole('button',{name:'Zobacz całą historię'}).click();
  await page.getByRole('combobox',{name:'Rodzaj operacji'}).selectOption('scan');
  await page.getByRole('combobox',{name:'Wynik operacji'}).selectOption('cancelled');
  await page.getByText('Brak operacji pasujących do filtra.',{exact:true}).waitFor();
  await page.getByRole('combobox',{name:'Wynik operacji'}).selectOption('all');
  await page.getByRole('button',{name:'Wyczyść historię'}).click();
  await page.getByRole('dialog').getByRole('button',{name:'Wyczyść',exact:true}).click();
  await page.getByText('Brak zapisanych operacji.',{exact:true}).waitFor();
  await page.evaluate(()=>jump('Stan dysku'));
  await page.getByRole('heading',{name:'Diagnostyka nośnika'}).waitFor();assert.equal(await page.getByRole('button',{name:'Znajdź plik do podglądu',exact:true}).count(),0);assert.equal(await page.getByRole('button',{name:'Przejdź do diagnostyki',exact:true}).count(),0);
  await page.locator('#homeBack').click();
  await page.getByText('91 GB',{exact:true}).waitFor();
  assert.equal(await page.locator('.tool-tile').count(),4);
  await page.evaluate(()=>{
    const files=['0.9.9','0.9.42'].flatMap((release,i)=>['',' (1)'].map((suffix,j)=>({
      id:i+'-'+j,cleanupEligible:true,path:'/storage/emulated/0/Download/Myhrome-'+release+'-arm64'+suffix+'.apk',size:100+i,time:50-i
    })));
    state={root:'Download',files,skipped:0};duplicates=[files.slice(0,2),files.slice(2)];
    families=versionFamilies(files,duplicates);decisions.clear();chosen.clear();expandedSections.clear();jump('Sprzątanie');
  });
  await page.getByRole('button',{name:'Kopie',exact:true}).click();
  const retained=page.locator('[data-section=copies] summary').filter({hasText:'Kopie bez zmian'});if(await retained.count())await retained.click();
  await page.locator('[data-section=copies]').getByRole('button',{name:/Zobacz wszystkie kopie/}).nth(1).waitFor();
  assert.equal(await page.locator('[data-section=copies]').getByRole('button',{name:/Zobacz wszystkie kopie/}).count(),2);
  await page.getByRole('button',{name:'Wersje',exact:true}).click();
  await page.getByRole('heading',{name:'Myhrome',exact:true}).waitFor();
  await page.locator('[data-section=versions] .keepbox').getByText('Myhrome-0.9.42-arm64.apk',{exact:true}).waitFor();
  assert.equal(await page.locator('[data-section=versions]').getByRole('button',{name:/Zobacz wszystkie kopie/}).count(),0);
  if(mobile){
    await page.evaluate(()=>{
      const old={id:'old',path:'/storage/emulated/0/Documents/Story-v1.txt',size:10,time:1,cleanupEligible:true,versionKey:'story',versionNumber:'1'};
      const newer={id:'new',path:'/storage/emulated/0/Documents/Story-v2.txt',size:20,time:2,cleanupEligible:true,versionKey:'story',versionNumber:'2'};
      const copy={id:'copy',path:'/storage/emulated/0/Documents/Story-v1 (1).txt',size:10,time:3,cleanupEligible:true};
      state={root:'Pamięć urządzenia',files:[old,newer,copy],skipped:0};duplicates=[[old,copy]];families=[[old,newer]];decisions.clear();versionQueue.clear();excludedCopies.clear();copyKeepers.clear();trashRows=[];excludedTrash.clear();
      openGroup(families[0],'Wersje');
    });
    await page.getByRole('button',{name:'Do kwarantanny',exact:true}).click();
    await page.locator('.decision-chip.move').filter({hasText:'Do kwarantanny'}).first().waitFor();
    assert.deepEqual(await page.evaluate(()=>validVersionQueue().map(p=>p.f.id)),['old']);
    assert.ok(await page.evaluate(()=>androidCopyPlan(cleanupEstimates(families,duplicates,[])).every(p=>p.f.id!=='old')));
    await page.getByRole('button',{name:'Wróć do sprzątania'}).click();
    await page.getByRole('button',{name:'Wykonaj sprzątanie'}).click();
    await page.locator('.confirm-summary-row[data-action=moves]').getByText('Do kwarantanny',{exact:true}).waitFor();assert.ok(await page.locator('.cleanup-confirm .confirm-total strong').isVisible());
    await page.getByRole('dialog').getByRole('button',{name:'Anuluj',exact:true}).click();
    await page.evaluate(()=>{versionQueue.clear();openGroup(families[0],'Wersje')});assert.deepEqual(await page.evaluate(()=>validVersionQueue().map(p=>[p.f.id,p.k.id,p.mode])),[['old','new','delete']]);
    await page.locator('.decision-chip.delete').filter({hasText:'Do usunięcia'}).first().waitFor();
    await page.getByRole('button',{name:'Wróć do sprzątania'}).click();
    assert.equal(await page.locator('.result-total h2').textContent(),'20 B');
    await page.getByRole('button',{name:'Wykonaj sprzątanie'}).click();
    await page.locator('.confirm-summary-row[data-action=versions]').getByText('10 B',{exact:true}).waitFor();
    await page.getByRole('dialog').getByRole('button',{name:'Anuluj',exact:true}).click();
  }
  if(!mobile){
    await page.evaluate(()=>confirmAndroidCleanup([],[],[{id:'bin',name:'Kosz C:',size:2000,count:1,deletable:true}],[]));
    const acceptBin=page.getByRole('checkbox',{name:'Potwierdzam opróżnienie całego kosza tego dysku, również poza skanowanym folderem.'});const executeBin=page.getByRole('button',{name:'Potwierdzam sprzątanie',exact:true});assert.ok(await executeBin.isDisabled());await acceptBin.check();assert.ok(await executeBin.isEnabled());await page.getByRole('dialog').getByRole('button',{name:'Anuluj',exact:true}).click();
    await page.evaluate(()=>{
      const old={id:'old',path:'Story-v1.txt',size:10,time:1,cleanupEligible:true,versionKey:'story',versionNumber:'1'},newer={id:'new',path:'Story-v2.txt',size:20,time:2,cleanupEligible:true,versionKey:'story',versionNumber:'2'};
      state={root:'C:/Users/Test/Downloads',files:[old,newer],skipped:0};duplicates=[];families=[[old,newer]];decisions.clear();versionQueue.clear();versionQueue.set(old.id,{f:old,k:newer,mode:'delete'});trashRows=[];jump('Sprzątanie');
    });
    assert.equal(await page.locator('.result-total h2').textContent(),'10 B');
    await page.getByRole('button',{name:'Wykonaj sprzątanie'}).click();
    await page.locator('.confirm-summary-row[data-action=versions]').getByText('10 B',{exact:true}).waitFor();
    await page.getByRole('dialog').getByRole('button',{name:'Przenieś do Kosza',exact:true}).click();
    await page.getByText('Sprzątanie zakończone',{exact:true}).waitFor();assert.equal(await page.locator('.completion-visual.completed').count(),1);
    assert.equal(await page.evaluate(()=>state===null),true);
    await page.getByRole('button',{name:'Gotowe',exact:true}).click();
    await page.locator('.tool-grid').getByRole('button',{name:/Sprzątanie/}).waitFor();
  }
  await page.evaluate(()=>jump('Przegląd'));
  await page.locator('.tool-grid').getByRole('button',{name:'Nadpisywanie wolnego miejsca',exact:true}).click();
  await page.locator('#title').getByText('Nadpisywanie wolnego miejsca',{exact:true}).waitFor();
  await page.getByRole('button',{name:'Całe dostępne wolne miejsce',exact:true}).waitFor();assert.equal(await page.getByRole('button',{name:'Całe dostępne wolne miejsce',exact:true}).getAttribute('aria-pressed'),'true');await page.getByRole('button',{name:'Wybrana ilość',exact:true}).click();await page.locator('#wipeAmount').fill('100');assert.ok(await page.getByRole('button',{name:'Rozpocznij nadpisywanie'}).isDisabled());await page.getByRole('button',{name:'Całe dostępne wolne miejsce',exact:true}).click();await page.getByText('Opcje zaawansowane',{exact:true}).click();await page.getByLabel('Metoda',{exact:true}).selectOption('three');
  assert.equal(await page.locator('#wipePasses').inputValue(),'3');
  assert.ok(await page.locator('#wipePasses').isDisabled());
  await page.getByText('Sekwencja: 00 / FF / losowy',{exact:true}).waitFor();
  await page.getByRole('button',{name:'Rozpocznij nadpisywanie'}).click();
  await page.getByRole('dialog').getByText('Weryfikacja: każdy przebieg',{exact:true}).waitFor();
  await page.getByRole('dialog').getByRole('button',{name:'Zamknij',exact:true}).click();
  await page.evaluate(()=>{resetCleanupScan();jump('Przegląd')});
  await page.locator('#preferences summary').click();await page.locator('#languagePicker').selectOption('en');
  await page.getByRole('button',{name:'Cleanup',exact:true}).waitFor();
  assert.equal(await page.locator('html').getAttribute('lang'),'en');
  await page.getByRole('button',{name:'Free-space overwrite',exact:true}).waitFor();
  await page.evaluate(()=>{window.originalHomeRpc=rpc;window.homeScanCalls=[];rpc=async(op,...args)=>{if(op==='scan'){window.homeScanCalls.push(args[0]);return null}return window.originalHomeRpc(op,...args)}});
  await page.getByRole('button',{name:'Cleanup',exact:true}).click();
  await page.waitForFunction(()=>window.homeScanCalls.length===1&&!locked);await page.evaluate(()=>{rpc=window.originalHomeRpc});
  await page.getByRole('heading',{name:'Cleanup',exact:true}).waitFor();assert.equal(await page.locator('.vector-scan-button').count(),0);
  await page.getByText('Scanning never deletes files.',{exact:true}).waitFor();
  await page.getByRole('button',{name:mobile?'Start scan':'Choose drive or folder',exact:true}).waitFor();
  assert.equal(await page.getByRole('heading',{name:'Find unnecessary files',exact:true}).count(),0,'Redundant heading must not return');
  await page.locator('#homeBack').click();
  await page.getByRole('button',{name:'Drive status',exact:true}).click();
  await page.getByRole('heading',{name:'Storage capacity'}).waitFor();
  await page.getByRole('button',{name:'Run benchmark'}).waitFor();
  await page.locator('#preferences summary').click();await page.locator('#languagePicker').selectOption('pl');
  await page.getByRole('heading',{name:'Pojemność nośnika'}).waitFor();
  await page.evaluate(()=>{const h=by('body');h.replaceChildren();showAndroidRecovery(h,{rows:[{id:'one',name:'test.jpg',path:'/DCIM/test.jpg',size:1200,kind:'trash'},{id:'two',name:'test.zip',path:'/Backups/test.zip',size:2000,kind:'backup'},{id:'three',name:'cached.jpg',path:'/DCIM/.thumbnails/cached.jpg',size:400,kind:'thumbnail'},{id:'four',name:'wrong.jpg',path:'/Android/.Trash/hlthumbs/wrong.jpg',size:500,kind:'trash'}]},'fixture')});
  assert.equal(await page.locator('.recovery-file').count(),2);
  await page.evaluate(()=>{const h=by('body');h.replaceChildren();showAndroidRecovery(h,{deep:true,rows:[{id:'deep1',name:'image.jpg',path:'/cache/x.db',size:2000,format:'jpg',kind:'embedded'},{id:'deep2',name:'thumb.png',path:'/DCIM/.thumbnails/x',size:1000,format:'png',kind:'thumbnail'},{id:'normal',name:'normal.jpg',path:'/DCIM/normal.jpg',size:1000,kind:'backup'}]},'fixture')});assert.equal(await page.locator('.recovery-file').count(),2);await page.locator('.recovery-file').filter({hasText:'image.jpg'}).getByText(/Osadzona kopia/).waitFor();await page.evaluate(()=>{const h=by('body');h.replaceChildren();showAndroidRecovery(h,{rows:[{id:'one',name:'test.jpg',path:'/DCIM/test.jpg',size:1200,kind:'trash'},{id:'two',name:'test.zip',path:'/Backups/test.zip',size:2000,kind:'backup'}]},'fixture')});
  await page.getByRole('checkbox',{name:'Wybierz test.jpg',exact:true}).check();
  await page.getByRole('button',{name:'Odzyskaj wybrane (1)',exact:true}).waitFor();
  await page.getByRole('combobox',{name:'Rodzaj danych',exact:true}).selectOption('backup');
  assert.equal(await page.locator('.recovery-file').count(),1);
  await page.getByRole('button',{name:'Zaznacz widoczne',exact:true}).click();
  await page.getByRole('button',{name:'Odzyskaj wybrane (2)',exact:true}).waitFor();
  await page.getByRole('button',{name:'Odznacz wszystkie',exact:true}).click();
  assert.ok(await page.getByRole('button',{name:'Odzyskaj wybrane (0)',exact:true}).isDisabled());
  // Exercise actual progress visual DOM at Android and Windows sizes.
  await page.evaluate(()=>{const h=by('body');h.replaceChildren();const p=card(h);operationVisual(p,'wipe');const progress=el('progress',null,p);window.qaWipeProgress=progress;updateOperationVisual(progress,.3,{requestedBytes:1000,passes:2,verify:true,pass:1,written:1000,read:200,completed:0,verified:0,phase:'Weryfikacja'})});
  assert.equal(await page.locator('.wipe-tile-grid .wipe-tile').count(),mobile?288:576);const mapBounds=await page.locator('.wipe-tile-grid').boundingBox();const parentBounds=await page.locator('.activity-wipe').boundingBox();assert.ok(mapBounds.width>=parentBounds.width*.95&&mapBounds.width>=(mobile?240:400)&&mapBounds.height>=100,'Wipe map must use the available width');
  assert.equal(await page.locator('.wipe-tile-grid .verified').count(),0);
  assert.ok(await page.locator('.wipe-tile-grid .read').count()>0);
  await page.screenshot({path:'screens/'+name+'-wipe-progress.png'});
  await page.evaluate(()=>updateOperationVisual(window.qaWipeProgress,.5,{requestedBytes:1000,passes:2,verify:true,pass:1,written:1000,read:1000,completed:1,verified:1,phase:'Przebieg zakończony'}));
  assert.equal(await page.locator('.wipe-tile-grid .verified').count(),mobile?288:576);
  await page.evaluate(()=>updateOperationVisual(window.qaWipeProgress,.55,{requestedBytes:1000,passes:2,verify:true,pass:2,written:1200,read:1000,completed:1,verified:1,phase:'Zapis'}));
  assert.equal(await page.locator('.wipe-tile-grid .verified').count(),0);
  for(const kind of ['scan','cleanup','recoveryCopy','benchmark']){
   await page.evaluate(kind=>{const h=by('body');h.replaceChildren();operationVisual(card(h),kind)},kind);
   assert.equal(await page.locator('.activity-'+kind+' .activity-art').count(),1);
   assert.equal(await page.locator('.gear').count(),0);
   await page.screenshot({path:'screens/'+name+'-'+kind+'-activity.png'});
  }
  await page.evaluate(()=>jump('Stan dysku'));await page.locator('.system-gauge').first().waitFor();await page.getByText('22%',{exact:true}).waitFor();await page.evaluate(()=>{window.originalMetricRpc=rpc;window.diskFillBefore=document.querySelector('.system-disk-bar span');rpc=async(op,...args)=>op==='systemMetrics'?{cpu:22,gpu:35,ramTotal:16e9,ramFree:8e9,volumes:[{name:'Test',total:256e9,free:64e9}]}:window.originalMetricRpc(op,...args)});await page.waitForFunction(()=>document.querySelector('.system-disk-bar span')?.style.width==='75%');assert.ok(await page.evaluate(()=>document.querySelector('.system-disk-bar span')===window.diskFillBefore),'Live disk bar was recreated');await page.evaluate(async()=>{rpc=window.originalMetricRpc;await recordHistory('cleanup',123,1,'ok');jump('Przegląd')});await page.locator('.cleanup-orb.fresh').waitFor();assert.equal(await page.locator('.cleanup-orb.fresh + .orb-art .orb-ring').evaluate(e=>getComputedStyle(e).animationName),'cleanup-ring');await page.locator('#preferences summary').click();await page.locator('#updateLink').click();await page.getByText('Dostępna wersja 0.5.7',{exact:true}).waitFor();await page.getByRole('dialog').getByRole('button',{name:'Zamknij',exact:true}).click();
  await page.evaluate(()=>{state={root:'Test',files:[],skipped:0};families=[];duplicates=[];trashRows=[];jump('Sprzątanie')});assert.ok(await page.locator('[data-section=trash] .category-check').isDisabled());assert.equal(await page.locator('[data-section=trash] .category-check').isChecked(),false);if(mobile){await page.locator('.screenshots-card').waitFor();assert.ok(await page.locator('.screenshot-date').inputValue());assert.equal(await page.getByRole('combobox',{name:'Pokaż zrzuty starsze niż'}).inputValue(),'3');assert.equal(await page.locator('.screenshot-date').isVisible(),false);await page.getByRole('combobox',{name:'Pokaż zrzuty starsze niż'}).selectOption('custom');assert.ok(await page.getByLabel('Pokaż zrzuty sprzed tej daty',{exact:true}).isVisible());await page.getByRole('combobox',{name:'Pokaż zrzuty starsze niż'}).selectOption('3');await page.getByText('Brak pasujących zrzutów ekranu.',{exact:true}).waitFor();await page.evaluate(()=>{window.originalShotRpc=rpc;rpc=async(op,...args)=>op==='screenshotsList'?{rows:[{id:'shot:1',name:'Screenshot.png',size:1024,time:1700000000000}]}:op==='screenshotImage'?'data:image/jpeg;base64,/9j/2Q==':window.originalShotRpc(op,...args);render()});await page.locator('.screenshot-tile').waitFor();assert.equal(await page.locator('.screenshot-check').isChecked(),false);await page.locator('.screenshot-thumb').click();await page.locator('.screenshot-preview[src]').waitFor();assert.equal(await page.locator('.screenshot-check').isChecked(),false);await page.getByRole('dialog').getByRole('button',{name:'Zamknij',exact:true}).click();await page.locator('.screenshot-check').check();assert.equal(await page.locator('.screenshot-check').isChecked(),true);assert.equal(await page.locator('.screenshots-card').getByRole('button',{name:'Przenieś do kosza',exact:true}).count(),0);assert.ok(await page.locator('.shot-plan').isVisible());assert.ok(await page.getByRole('button',{name:'Wykonaj sprzątanie',exact:true}).isEnabled());
    const patchResult=await page.evaluate(()=>{const a={id:'0',path:'/storage/emulated/0/Pictures/Screenshots/a.png',size:1024,group:-1},b={id:'1',path:'/storage/emulated/0/Download/b.zip',size:50,group:-1};state={root:'Test',scanId:'old',count:2,files:[a,b],skipped:0};excludedCopies.add('1');applyScreenshotPatch({previousScanId:'old',scanId:'new',removed:['0'],count:1});return [state.scanId,state.files.length,state.files[0].id,state.files[0].path,excludedCopies.has('0'),trashRows===null]});assert.deepEqual(patchResult,['new',1,'0','/storage/emulated/0/Download/b.zip',true,true]);
    await page.evaluate(()=>{rpc=window.originalShotRpc;render()});}
  // A stale trash reply must not cross a scan boundary; read failures are not empty bins.
  await page.evaluate(async()=>{const original=rpc;try{resetCleanupScan();state={root:'A',files:[],skipped:0};let resolveOld;rpc=(op,...args)=>op==='trashList'?new Promise(r=>resolveOld=r):original(op,...args);const old=loadTrash();resetCleanupScan();state={root:'B',files:[],skipped:0};rpc=(op,...args)=>op==='trashList'?Promise.resolve({rows:[{id:'current',size:10,deletable:true}]}):original(op,...args);await loadTrash();resolveOld({rows:[{id:'stale',size:20,deletable:true}]});await old;if(trashRows?.[0]?.id!=='current')throw Error('Stale trash response applied');invalidateTrash();rpc=(op,...args)=>op==='trashList'?Promise.reject(Error('fixture denied')):original(op,...args);await loadTrash();if(trashRows!==null||!trashError||androidTrashPlan(trashRows).length)throw Error('Trash failure treated as success');}finally{rpc=original}jump('Sprzątanie')});
  await page.getByRole('button',{name:'Ponów odczyt kosza',exact:true}).waitFor();await page.getByRole('button',{name:'Ponów odczyt kosza',exact:true}).click();await page.getByRole('button',{name:'Ponów odczyt kosza',exact:true}).waitFor({state:'detached'});await page.waitForFunction(()=>trashRows?.[0]?.id==='trash-1');
  if(mobile){await page.evaluate(async()=>{const original=rpc;try{const scanId='scan-current',calls=[];rpc=async(op,...args)=>{if(op!=='page')return original(op,...args);calls.push(args);return Array.from({length:Math.min(256,257-Number(args[0]))},(_,i)=>({id:String(Number(args[0])+i),path:'file-'+(Number(args[0])+i),size:10,group:-1}));};const s={scanId,count:257};await loadPhoneScan(s);if(s.files.length!==257||calls.length!==2||calls.some(a=>a[1]!==scanId))throw Error('Incorrect scan paging');rpc=async()=>[{id:'wrong',path:'x',size:10}];let rejected=false;try{await loadPhoneScan({scanId,count:1})}catch{rejected=true}if(!rejected)throw Error('Invalid page accepted');}finally{rpc=original}});}
  assert.deepEqual(errors,[]);
  await page.close();
 }
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
