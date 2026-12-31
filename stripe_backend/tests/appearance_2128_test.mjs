import assert from 'node:assert/strict';
import vm from 'node:vm';
import fs from 'node:fs';
const worker=fs.readFileSync(new URL('../worker.js',import.meta.url),'utf8');
const shell=worker.split('const ADMIN_HTML = ')[1].split('</html>')[0];
const buttons=shell.split('<nav class="tabs">')[1].split('</nav>')[0];
const script=shell.split('/* DP_NAV_2128 */')[1].split('const $ =')[0].replaceAll('\\\\','\\');
const storage=new Map();
function mount(){
 const original=Array.from(buttons.matchAll(/<(div|button) [^>]*>([^<]*)/g),m=>({
     textContent:m[2],classList:{contains:()=>m[1]==='div',toggle(k,v){this.hidden=v}}
 }));
 const nav={children:original.slice(),parentNode:true,append(...nodes){
   this.children=this.children.filter(x=>!nodes.includes(x)).concat(nodes)
 },before(node){this.tools=node}};
 const root={dataset:{},style:{setProperty(){}}};
 const document={documentElement:root,querySelector:()=>nav,getElementById:()=>null,
 createElement:()=>({setAttribute(){},options:[],add(o){this.options.push(o)},append(...items){this.items=items}})};
 vm.runInNewContext(script,{document,Option:class{},localStorage:{getItem:k=>storage.get(k),setItem:(k,v)=>storage.set(k,v)}});
 const [sel,search]=nav.tools.items;
 assert.equal(sel.options.length,10);
 assert.equal(original.length,21);
 return {sel,search,nav,root,original};
}
const {sel,search,nav,root,original}=mount();
for(let i=0;i<10;i++){
 sel.value=String(i);sel.onchange();
 assert.equal(root.dataset.dpstyle,String(i));
 assert.equal(nav.children.length,original.length);
 assert.ok(original.every(x=>nav.children.includes(x)));
 search.value='auditoria';search.oninput();
 assert.equal(original.filter(x=>!x.classList.hidden&&!x.classList.contains()).length,1);
 search.value='';search.oninput();assert.ok(original.every(x=>!x.classList.hidden));
}
assert.equal(mount().sel.value,'9');
console.log('OK: 10 temas, 16 pestañas, 5 grupos, filtro y preferencia local');
