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
