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
    const send=m=>setTimeout(()=>window.receive({n:m.n,value:m.op==='capacity'?{label:mobile?'Pamięć telefonu':'Dysk C:',total:256e9,free:91e9}:m.op==='view'?true:[]}),1);
    if(mobile)window.MyleanerAndroid={send:raw=>send(JSON.parse(raw))};
    else window.chrome.webview={addEventListener(){},postMessage:send};
  },{mobile});
  await page.goto('file://'+process.cwd()+'/app/index.html');
  await page.getByText('91 GB',{exact:true}).waitFor();
  await page.evaluate(()=>{
    const file=(id,path,size,eligible=false)=>({id,path,size,time:1700000000000,eligible});
    const a=file('a','Umowa.pdf',3400000),b=file('b','Umowa (1).pdf',3400000,true),c=file('c','Mytify_0.7_source.zip',91000000),d=file('d','Mytify_1.0_source.zip',124000000);
    state={root:'Pobrane',files:[a,b,c,d],skipped:0};duplicates=[[a,b]];families=[[c,d]];if(!android)chosen.set('b','a');render();
  });
  await page.getByText('91 GB',{exact:true}).waitFor();
  await page.screenshot({path:'screens/'+name+'-przeglad.png'});
  await page.getByRole('button',{name:/Identyczne kopie/}).click();
  if(mobile)await page.locator('.group-link').first().click();
  await page.locator('.location').first().waitFor();assert.equal(await page.locator('.location').count(),2);
  await page.screenshot({path:'screens/'+name+'-kopie.png'});
  assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),'layout exceeds '+name+' viewport');
  if(!mobile){
    await page.getByRole('button',{name:/Sprawdź plan/}).click();const confirm=page.getByRole('button',{name:/Potwierdzam · Przenieś/});assert.equal(await confirm.isDisabled(),true);
    await page.getByRole('dialog').getByRole('button',{name:'Podgląd Umowa (1).pdf',exact:true}).click();
    await page.waitForFunction(()=>Array.from(document.querySelectorAll('dialog button')).some(b=>b.textContent.startsWith('Potwierdzam')&&!b.disabled));
    await page.getByRole('button',{name:'Zamknij',exact:true}).click();
  }else{await page.evaluate(()=>window.goBack());await page.locator('.group-link').first().waitFor();}
  await page.locator('aside button').filter({hasText:'Wersje'}).click();if(mobile)await page.locator('.group-link').first().click();
  await page.locator('.pair select').first().waitFor();assert.equal(await page.locator('.pair select').count(),2);
  assert.deepEqual(errors,[]);
  await page.close();
 }
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
