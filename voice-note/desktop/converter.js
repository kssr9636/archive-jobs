{
const $=s=>document.querySelector(s);
const esc=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const pad=n=>String(n).padStart(2,'0');
const hms=s=>{s=Math.max(0,Math.floor(s));return (s>=3600?Math.floor(s/3600)+':':'')+pad(Math.floor(s/60)%60)+':'+pad(s%60)};
const mins=s=>s<90?'1분 이내':'약 '+Math.round(s/60)+'분';
const AUD=/\.(m4a|mp3|wav|aac|ogg|flac|wma|webm|mp4|amr|3gp)$/i, SUF=' 변환본.txt';
const PY_URL='https://www.python.org/ftp/python/3.12.10/python-3.12.10-embed-amd64.zip';
const PIP_URL='https://bootstrap.pypa.io/get-pip.py';
const COLAB='https://colab.research.google.com/drive/1O_fX0ui1kdTCtOIg0BVCfIRRK4x_3Hln';
const SKEY='vn-desktop-v1';
const MODELS={small:'보통 (권장 · 처음 한 번 약 500MB 받기)','large-v3-turbo':'정확하게 (처음 한 번 약 1.6GB 받기 · 느림)'};
const box=$('#conv');
let D=null,base='',py='',ready=false,busy=false,timer=null,sizes={},failed={},recent=[];
let cfg={folder:'',model:'small',auto:true};
try{Object.assign(cfg,JSON.parse(localStorage.getItem(SKEY))||{})}catch(e){}
const saveCfg=()=>{try{localStorage.setItem(SKEY,JSON.stringify(cfg))}catch(e){}};
const errMsg=e=>String((e&&e.message)||e);

/* ---------- 화면 ---------- */
function showOutside(state){
 let h='<h2>녹음 파일 자동 변환</h2>';
 if(state==='available')h+='<p class="sub">이 컴퓨터에 앱으로 설치하면, 고른 폴더(구글 드라이브 폴더 등)에 녹음이 생길 때마다 자동으로 글로 바꿔 녹음 옆에 저장합니다.</p><div class="row"><button type="button" class="main" id="inst">이 컴퓨터에 앱으로 설치</button></div>';
 else if(state==='installed')h+='<p class="sub">이 컴퓨터에 앱이 설치되어 있습니다. 녹음 파일 변환은 설치된 앱 창에서 할 수 있습니다.</p><div class="row"><button type="button" class="main" id="openapp">설치된 앱 열기</button></div>';
 else h+='<p class="sub">녹음 파일 변환은 Claude 데스크톱 앱에서 이 페이지를 연 뒤 "앱으로 설치"를 하면 쓸 수 있습니다.</p>';
 h+='<p class="sub">설치 없이 쓰려면: <a href="'+COLAB+'" target="_blank" rel="noopener">구글 Colab 녹음 변환기 열기 ↗</a> (구글 드라이브 같은 폴더에 자동 저장)</p>';
 box.innerHTML=h;
 const b=$('#inst');if(b)b.onclick=()=>D.install.request().then(r=>{if(r==='installed')box.querySelector('.sub').textContent='설치를 시작했습니다. 설치가 끝나면 시작 메뉴나 바탕화면에서 "말로 쓰는 기록장"을 열어 주세요.'}).catch(()=>{});
 const o=$('#openapp');if(o)o.onclick=()=>D.install.open&&D.install.open().catch(()=>{});
}
function showApp(){
 box.innerHTML=`<h2>녹음 파일 자동 변환 (이 컴퓨터)</h2>
 <p class="sub" id="cintro"></p>
 <div class="row" id="setuprow" hidden><button type="button" class="main" id="setup">변환 준비하기</button><button type="button" id="perm" hidden>권한 설정 열기</button></div>
 <div id="cmain" hidden>
  <div class="row"><input type="text" id="cfolder" aria-label="녹음 폴더" placeholder="녹음 파일이 있는 폴더"><button type="button" id="cpick">폴더 고르기</button></div>
  <div class="row"><select id="cmodel" aria-label="변환 방식">${Object.entries(MODELS).map(([k,v])=>`<option value="${k}">${v}</option>`).join('')}</select>
  <label class="chk"><input type="checkbox" id="cauto">앱이 켜져 있는 동안 3분마다 새 녹음을 찾아 자동 변환</label></div>
  <div class="row"><button type="button" class="main" id="cgo">지금 변환하기</button><button type="button" id="cstop" hidden>중지</button></div>
 </div>
 <div class="prog" aria-hidden="true"><i id="cbar"></i></div>
 <p id="cstat" role="status"></p>
 <ul id="cdone"></ul>`;
 $('#setup').onclick=startSetup;
 $('#perm').onclick=()=>D.permissions.manage().then(boot).catch(()=>{});
 $('#cfolder').value=cfg.folder;$('#cmodel').value=cfg.model;$('#cauto').checked=cfg.auto;
 $('#cfolder').onchange=e=>{cfg.folder=e.target.value.trim().replace(/[\\/]+$/,'');saveCfg()};
 $('#cmodel').onchange=e=>{cfg.model=e.target.value;saveCfg()};
 $('#cauto').onchange=e=>{cfg.auto=e.target.checked;saveCfg()};
 $('#cpick').onclick=()=>openBrowser(cfg.folder);
 $('#cgo').onclick=()=>scan(true);
 $('#cstop').onclick=stopNow;
 $('#cdone').onclick=e=>{const b=e.target.closest('button[data-p]');if(!b)return;
  (b.dataset.a==='open'?D.shell.openPath(b.dataset.p):D.shell.showItemInFolder(b.dataset.p)).catch(err=>stat('열지 못했습니다: '+esc(errMsg(err))))};
}
function stat(h,pct){const el=$('#cstat');if(el)el.innerHTML=h;if(pct!=null&&$('#cbar'))$('#cbar').style.width=Math.round(pct*100)+'%'}
function intro(t){const el=$('#cintro');if(el)el.textContent=t}
function renderRecent(){const el=$('#cdone');if(!el)return;el.innerHTML=recent.slice(0,8).map(r=>`<li><span>${r.ok?'✓':'✕'} ${esc(r.name)}${r.ok?'':' · '+esc(r.err)}</span>${r.ok?`<button type="button" data-a="open" data-p="${esc(r.out)}">변환본 열기</button><button type="button" data-a="dir" data-p="${esc(r.out)}">폴더 보기</button>`:''}</li>`).join('')}

/* ---------- 프로그램 실행 ---------- */
let current=null;
function runProc(cmd,args,onLine){
 return new Promise((res,rej)=>{
  const p=D.childProcess.spawn(cmd,args,{cwd:base});current=p;
  let out='',err='',buf='';
  p.stdout.on('data',c=>{out=(out+c).slice(-8000);buf+=c;let i;while((i=buf.indexOf('\n'))>=0){const l=buf.slice(0,i).trim();buf=buf.slice(i+1);if(l&&onLine)try{onLine(l)}catch(e){}}});
  p.stderr.on('data',c=>{err=(err+c).slice(-4000)});
  p.on('error',e=>{current=null;rej(e)});
  p.on('close',code=>{current=null;code===0?res(out):rej(new Error(lastLine(out)||lastLine(err)||('종료 코드 '+code)))});
 });
}
function lastLine(t){const ls=String(t).trim().split(/\r?\n/).filter(Boolean);for(let i=ls.length-1;i>=0;i--){try{const j=JSON.parse(ls[i]);if(j.stage==='error')return j.msg}catch(e){}}return ls.slice(-3).join(' ').slice(-400)}
let stopped=false;
function stopNow(){stopped=true;if(current)current.kill().catch(()=>{});stat('중지했습니다.',0)}

/* ---------- 처음 한 번 준비 ---------- */
async function pickBase(){
 const home=await D.os.homedir();
 const homeBase=home.replace(/[\\/]+$/,'')+'\\AppData\\Local\\VoiceNote';
 // 사용자 이름에 한글이 있으면 일부 변환 부품이 경로를 못 읽어서 C:\VoiceNote를 씁니다.
 if(/[^\x00-\x7f]/.test(homeBase)){try{await D.fs.mkdir('C:\\VoiceNote',{recursive:true});return 'C:\\VoiceNote'}catch(e){}}
 await D.fs.mkdir(homeBase,{recursive:true});return homeBase;
}
async function startSetup(){
 $('#setup').disabled=true;stopped=false;
 try{
  const st=await D.permissions.request(['full-access','notifications']).catch(e=>({'full-access':'unavailable'}));
  if(st['full-access']!=='granted'){
   intro('변환하려면 이 앱이 이 컴퓨터에서 프로그램을 실행하고 파일을 저장할 수 있도록 허락해 주셔야 합니다.');
   $('#perm').hidden=st['full-access']!=='denied';$('#setup').disabled=false;return;
  }
  base=await pickBase();py=base+'\\python\\python.exe';
  await D.fs.mkdir(base+'\\python',{recursive:true});
  if(!await D.fs.exists(py)){
   stat('<b>1/4</b> 변환 엔진(파이썬) 받는 중… 약 10MB',0.05);
   await runProc('curl.exe',['-L','--fail','-sS','-o',base+'\\py.zip',PY_URL]);
   await runProc('tar.exe',['-xf',base+'\\py.zip','-C',base+'\\python']);
  }
  const pth=(await D.fs.readdir(base+'\\python')).find(e=>/\._pth$/i.test(e.name));
  if(pth){const f=base+'\\python\\'+pth.name;const t=await D.fs.readFile(f,'utf8');if(/^#\s*import site/m.test(t))await D.fs.writeFile(f,t.replace(/^#\s*import site/m,'import site'),'utf8')}
  if(!await D.fs.exists(base+'\\python\\Scripts\\pip.exe')){
   stat('<b>2/4</b> 설치 도구 받는 중…',0.15);
   await runProc('curl.exe',['-L','--fail','-sS','-o',base+'\\get-pip.py',PIP_URL]);
   await runProc(py,[base+'\\get-pip.py','--no-warn-script-location','--disable-pip-version-check']);
  }
  stat('<b>3/4</b> 변환 프로그램 설치 중… 약 100MB, 몇 분 걸립니다',0.3);
  await runProc(py,['-m','pip','install','--no-warn-script-location','--disable-pip-version-check','faster-whisper==1.2.1','av<17']);
  await D.fs.writeFile(base+'\\vn.py',VN_PY,'utf8');
  stat('<b>4/4</b> 음성 인식 모델 받는 중… ('+esc(MODELS[cfg.model])+') 인터넷 속도에 따라 5~20분 걸립니다',0.6);
  await runProc(py,[base+'\\vn.py','download',cfg.model]);
  await D.fs.writeFile(base+'\\ready.txt',new Date().toISOString(),'utf8');
  stat('<b>준비 완료!</b> 이제 녹음 폴더를 골라 주세요.',1);
  await boot();
 }catch(e){
  if(stopped)return;
  stat('준비 중 문제가 생겼습니다: '+esc(errMsg(e))+'<br>인터넷 연결을 확인하고 "변환 준비하기"를 다시 눌러 주세요. 이미 받은 것은 건너뜁니다.',0);
  $('#setup').disabled=false;
 }
}

/* ---------- 폴더 고르기 ---------- */
let bpath='';
async function drives(){const out=[];for(const L of 'CDEFGHIJKLMNOPQRSTUVWXYZ'){try{if(await D.fs.exists(L+':\\'))out.push(L+':')}catch(e){}}return out}
async function openBrowser(start){
 bpath=start&&await D.fs.exists(start).catch(()=>false)?start:'';
 if(!bpath){const g=await findDrive();if(g)bpath=g}
 await drawBrowser();$('#fdlg').showModal();
}
async function drawBrowser(){
 $('#fpath').textContent=bpath||'내 컴퓨터';
 let items=[];
 if(!bpath)items=(await drives()).map(d=>({name:d+'\\',p:d}));
 else{try{items=(await D.fs.readdir(bpath)).filter(e=>e.isDirectory&&!e.name.startsWith('.')&&!e.name.startsWith('$')).sort((a,b)=>a.name.localeCompare(b.name,'ko')).map(e=>({name:e.name,p:bpath+'\\'+e.name}))}catch(e){items=[]}}
 $('#flist').innerHTML=items.length?items.map(i=>`<li><button type="button" data-p="${esc(i.p)}">📁 ${esc(i.name)}</button></li>`).join(''):'<li style="padding:10px;color:var(--mute)">안에 폴더가 없습니다.</li>';
 $('#fok').disabled=!bpath;$('#fup').disabled=!bpath;
}
$('#flist').addEventListener('click',e=>{const b=e.target.closest('button[data-p]');if(b){bpath=b.dataset.p;drawBrowser()}});
$('#fup').addEventListener('click',()=>{const i=bpath.lastIndexOf('\\');bpath=/^[A-Z]:$/i.test(bpath)?'':(i>2?bpath.slice(0,i):bpath.slice(0,2));drawBrowser()});
$('#fcancel').addEventListener('click',()=>$('#fdlg').close());
$('#fok').addEventListener('click',()=>{cfg.folder=bpath;saveCfg();$('#cfolder').value=bpath;$('#fdlg').close();stat('녹음 폴더를 정했습니다. "지금 변환하기"를 누르거나 자동 변환을 기다려 주세요.',0);scan(true)});
async function findDrive(){
 for(const d of await drives()){for(const n of ['내 드라이브','My Drive']){const p=d+'\\'+n;if(await D.fs.exists(p).catch(()=>false))return p}}
 return '';
}
async function findFolderNamed(root,name,limit=400){
 const q=[root];let seen=0;
 while(q.length&&seen<limit){const d=q.shift();seen++;let es=[];try{es=await D.fs.readdir(d)}catch(e){continue}
  for(const e of es){if(!e.isDirectory||e.name.startsWith('.'))continue;const p=d+'\\'+e.name;if(e.name===name)return p;q.push(p)}}
 return '';
}

/* ---------- 찾기와 변환 ---------- */
async function listAudio(dir,depth){
 let out=[],es=[];try{es=await D.fs.readdir(dir)}catch(e){return out}
 const names=new Set(es.map(e=>e.name));
 for(const e of es){
  const p=dir+'\\'+e.name;
  if(e.isDirectory&&depth<3&&!e.name.startsWith('.'))out=out.concat(await listAudio(p,depth+1));
  else if(e.isFile&&AUD.test(e.name)){const on=e.name.replace(/\.[^.]+$/,'')+SUF;out.push({p,name:e.name,out:dir+'\\'+on,done:names.has(on)})}
 }
 return out;
}
async function scan(manual){
 if(busy||!ready)return;
 if(!cfg.folder){if(manual)stat('먼저 "폴더 고르기"로 녹음 파일이 있는 폴더를 정해 주세요.');return}
 busy=true;stopped=false;$('#cgo').disabled=true;
 try{
  if(!await D.fs.exists(cfg.folder)){stat('녹음 폴더를 찾지 못했습니다: '+esc(cfg.folder)+'<br>구글 드라이브 데스크톱이 켜져 있는지 확인하거나, 폴더를 다시 골라 주세요.');return}
  const all=await listAudio(cfg.folder,0);
  const todo=[];
  for(const x of all){
   if(x.done||failed[x.p])continue;
   let s;try{s=await D.fs.stat(x.p)}catch(e){continue}
   // 아직 올라오는 중인 파일은 다음 확인 때 변환합니다.
   const stable=sizes[x.p]===s.size||Date.now()-s.mtimeMs>60000;sizes[x.p]=s.size;
   if(stable)todo.push(x);
  }
  if(!todo.length){if(manual)stat('새로 변환할 녹음이 없습니다. (녹음 '+all.length+'개 중 '+all.filter(x=>x.done).length+'개 변환 완료)',all.length?1:0);else stat('새 녹음을 기다리는 중입니다… (마지막 확인 '+new Date().toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit'})+')');return}
  $('#cstop').hidden=false;
  for(let i=0;i<todo.length&&!stopped;i++)await convert(todo[i],i+1,todo.length);
 }catch(e){stat('폴더를 확인하는 중 문제가 생겼습니다: '+esc(errMsg(e)))}
 finally{busy=false;$('#cgo').disabled=false;$('#cstop').hidden=true}
}
async function convert(x,i,n){
 const tag='<b>['+i+'/'+n+'] '+esc(x.name)+'</b> · ';
 stat(tag+'준비 중…',0);
 const t0=Date.now();
 try{
  await runProc(py,[base+'\\vn.py','run',x.p,x.out,cfg.model],l=>{
   const j=JSON.parse(l);
   if(j.stage==='load')stat(tag+'음성 인식 모델 불러오는 중… (새 모델이면 처음 한 번 내려받습니다)',0);
   else if(j.stage==='read')stat(tag+'녹음 파일 읽는 중…',0);
   else if(j.stage==='transcribe')stat(tag+'변환 시작 · 길이 '+hms(j.total),0);
   else if(j.stage==='progress'){const f=j.done/j.total,left=f>0.02?(Date.now()-t0)/1000/f*(1-f):null;stat(tag+Math.round(f*100)+'% ('+hms(j.done)+' / '+hms(j.total)+')'+(left!=null?' · 남은 시간 '+mins(left):''),f)}
  });
  recent.unshift({ok:true,name:x.name,out:x.out});renderRecent();
  stat(tag+'완료! 녹음 옆에 "'+esc(x.name.replace(/\.[^.]+$/,'')+SUF)+'"로 저장했습니다. (걸린 시간 '+mins((Date.now()-t0)/1000)+')',1);
  D.notification.show({body:'변환 완료: '+x.name}).catch(()=>{});
  try{
   const txt=await D.fs.readFile(x.out,'utf8');
   const segs=[];let dur=0;
   for(const l of txt.split(/\r?\n/)){const m=l.match(/^\[(\d+):(\d+):(\d+)\]\s*(.*)$/);if(m){const at=+m[1]*3600+ +m[2]*60+ +m[3];segs.push({at,t:m[4]});dur=Math.max(dur,at)}}
   if(window.vnAddNote)window.vnAddNote(x.name.replace(/\.[^.]+$/,'')+' 변환본',x.name,segs,dur);
  }catch(e){}
 }catch(e){
  if(stopped)return;
  failed[x.p]=true;recent.unshift({ok:false,name:x.name,err:errMsg(e).slice(0,160)});renderRecent();
  stat(tag+'변환하지 못했습니다: '+esc(errMsg(e).slice(0,200)),0);
 }
}

/* ---------- 시작 ---------- */
function drawIcon(){const c=document.createElement('canvas');c.width=c.height=256;const g=c.getContext('2d');
 g.fillStyle='#e0322b';g.beginPath();g.arc(128,128,124,0,Math.PI*2);g.fill();
 g.fillStyle='#fff';g.beginPath();g.roundRect(100,52,56,100,28);g.fill();
 g.strokeStyle='#fff';g.lineWidth=14;g.lineCap='round';g.beginPath();g.arc(128,124,52,0.15*Math.PI,0.85*Math.PI);g.stroke();
 g.beginPath();g.moveTo(128,178);g.lineTo(128,206);g.stroke();return c.toDataURL('image/png')}
async function boot(){
 showApp();
 const fa=await D.permissions.state('full-access').catch(()=>'unavailable');
 if(fa!=='granted'){
  intro('처음 한 번 "변환 준비하기"를 누르면 변환 프로그램과 음성 인식 모델을 이 컴퓨터에 받습니다. 그다음부터는 고른 폴더에 새 녹음이 생기면 자동으로 글로 바꿔 녹음 옆에 저장합니다.');
  $('#setuprow').hidden=false;if(fa==='denied'){$('#perm').hidden=false;intro('이 앱의 실행 권한이 꺼져 있습니다. "권한 설정 열기"에서 켜 주세요.')}
  return;
 }
 base=await pickBase();py=base+'\\python\\python.exe';
 ready=await D.fs.exists(base+'\\ready.txt').catch(()=>false)&&await D.fs.exists(py).catch(()=>false);
 if(!ready){intro('처음 한 번 "변환 준비하기"를 누르면 변환 프로그램과 음성 인식 모델(약 0.6GB)을 이 컴퓨터에 받습니다. 10~30분 걸릴 수 있습니다.');$('#setuprow').hidden=false;return}
 await D.fs.writeFile(base+'\\vn.py',VN_PY,'utf8').catch(()=>{});
 intro('고른 폴더와 그 안의 폴더에서 녹음을 찾아, 녹음 옆에 "○○ 변환본.txt"로 저장합니다. 구글 드라이브 데스크톱 폴더를 고르면 드라이브에도 자동으로 올라갑니다.');
 $('#cmain').hidden=false;
 if(!cfg.folder){const g=await findDrive();if(g){const f=await findFolderNamed(g,'정보조직론(녹음)');cfg.folder=f||'';saveCfg();$('#cfolder').value=cfg.folder}}
 if(!cfg.folder)stat('"폴더 고르기"를 눌러 녹음 파일이 있는 폴더를 정해 주세요.');
 clearInterval(timer);timer=setInterval(()=>{if(cfg.auto)scan(false)},180000);
 if(cfg.folder)scan(true);
}
(async()=>{
 if(!(window.claude&&claude.use)){showOutside('unavailable');return}
 D=await claude.use('desktop').catch(()=>null);
 if(D&&D.fs){D.app.dock.setIcon(drawIcon()).catch(()=>{});boot().catch(e=>stat('시작하지 못했습니다: '+esc(errMsg(e))));return}
 const st=D&&D.install?await D.install.state().catch(()=>'unavailable'):'unavailable';
 showOutside(st);
})();
}
