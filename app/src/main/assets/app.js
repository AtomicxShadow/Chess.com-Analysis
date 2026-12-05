const $=id=>document.getElementById(id);
let games=[],selected=null,chess=null,history=[],ply=0,callbacks={},seq=0,username="",analysis=[];
const symbols={w:{k:"♔",q:"♕",r:"♖",b:"♗",n:"♘",p:"♙"},b:{k:"♚",q:"♛",r:"♜",b:"♝",n:"♞",p:"♟"}};
const categories={
 brilliant:{label:"Brilliant",icon:"✦"},best:{label:"En iyi",icon:"★"},excellent:{label:"Mükemmel",icon:"◆"},
 good:{label:"İyi",icon:"✓"},inaccuracy:{label:"Yanlışlık",icon:"?"},mistake:{label:"Hata",icon:"⚠"},
 blunder:{label:"Vahim hata",icon:"×"},missed_win:{label:"Kaçırılan kazanç",icon:"⌁"}
};
function native(url){return new Promise((resolve,reject)=>{const id="cb"+(++seq);callbacks[id]={resolve,reject};Android.fetchJson(url,id);});}
window.__nativeResult=(id,raw)=>{const c=callbacks[id];if(!c)return;delete callbacks[id];try{const x=JSON.parse(raw);if(!x.ok)throw Error(x.error);let data=x.data;if(typeof data==="string"){try{data=JSON.parse(data)}catch(_){}}c.resolve(data);}catch(e){c.reject(e);}};
function showStatus(s){$("status").textContent=s;}
function safeName(s){return /^[a-zA-Z0-9_-]{1,30}$/.test(s);}
$("loadBtn").onclick=loadPlayer;$("username").addEventListener("keydown",e=>{if(e.key==="Enter")loadPlayer();});
async function loadPlayer(){
 username=$("username").value.trim();if(!safeName(username)){showStatus("Geçerli bir Chess.com kullanıcı adı gir.");return;}
 $("loadBtn").disabled=true;showStatus("Profil ve maç arşivleri yükleniyor…");$("games").innerHTML="";
 try{
  const profile=await native("https://api.chess.com/pub/player/"+encodeURIComponent(username));
  const archives=await native("https://api.chess.com/pub/player/"+encodeURIComponent(username)+"/games/archives");
  const urls=(archives.archives||[]).slice(-6).reverse();games=[];
  for(const url of urls){const data=await native(url);games.push(...(data.games||[]));}
  games.sort((a,b)=>(b.end_time||0)-(a.end_time||0));renderProfile(profile);renderGames();
  $("allBtn").classList.toggle("hidden",(archives.archives||[]).length<=6);
  $("allBtn").onclick=()=>loadAll(archives.archives||[]);
  showStatus(games.length+" maç yüklendi · Son 6 arşiv");
 }catch(e){showStatus("Yüklenemedi: "+e.message+" · Kullanıcı adı ve internet bağlantısını kontrol et.");}
 finally{$("loadBtn").disabled=false;}
}
function renderProfile(p){$("profile").classList.remove("hidden");$("profile").innerHTML="<div><strong>"+esc(p.username||username)+"</strong><small>Chess.com oyuncusu</small></div><div style='text-align:right'><strong>"+esc(p.title||"PLAYER")+"</strong><small>Herkese açık profil</small></div>";}
async function loadAll(urls){
 $("allBtn").disabled=true;showStatus("Tüm arşivler yükleniyor… ("+urls.length+" ay)");
 try{
  const seen=new Set(games.map(g=>g.url));
  for(let i=0;i<urls.length;i++){const data=await native(urls[urls.length-1-i]);for(const g of data.games||[])if(!seen.has(g.url)){games.push(g);seen.add(g.url);}showStatus("Arşivler yükleniyor: "+(i+1)+"/"+urls.length);}
  games.sort((a,b)=>(b.end_time||0)-(a.end_time||0));renderGames();showStatus("Tamamlandı · "+games.length+" maç");$("allBtn").classList.add("hidden");
 }catch(e){showStatus("Arşiv yükleme durdu: "+e.message);}
 finally{$("allBtn").disabled=false;}
}
function esc(s){return String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));}
function renderGames(){
 if(!games.length){$("games").innerHTML='<div class="empty">Bu hesapta herkese açık maç bulunamadı.</div>';return;}
 $("games").innerHTML=games.map((g,i)=>{
  const me=(g.white?.username||"").toLowerCase()===username.toLowerCase()?g.white:g.black;
  const opp=me===g.white?g.black:g.white,result=me?.result||"";
  const won=result==="win",drawn=["agreed","repetition","stalemate","insufficient","50move","timevsinsufficient"].includes(result);
  const label=won?"GALİBİYET":drawn?"BERABERE":"MAĞLUBİYET",cls=won?"win":drawn?"draw":"loss";
  const date=new Date((g.end_time||0)*1000).toLocaleDateString("tr-TR",{day:"numeric",month:"short",year:"numeric"});
  return '<div class="game" data-index="'+i+'"><div class="avatar">♟</div><div class="game-main"><b>'+esc(opp?.username||"Rakip")+'</b><small>'+date+' · '+esc(g.time_class||"chess")+' · '+esc(me?.rating||"—")+' / '+esc(opp?.rating||"—")+'</small></div><span class="result '+cls+'">'+label+'</span></div>';
 }).join("");
 document.querySelectorAll(".game").forEach(el=>el.onclick=()=>openGame(+el.dataset.index));
}
function openGame(i){
 selected=games[i];chess=new Chess();
 if(!chess.load_pgn(selected.pgn||"")){$("status").textContent="Bu maçın PGN kaydı çözümlenemedi.";return;}
 history=chess.history({verbose:true});ply=0;analysis=[];
 $("home").classList.remove("active");$("detail").classList.add("active");
 const me=selected.white?.username?.toLowerCase()===username.toLowerCase()?selected.white:selected.black;
 const opp=me===selected.white?selected.black:selected.white;
 $("gameHead").innerHTML='<div class="game-title"><h2>'+esc(me.username)+' vs '+esc(opp.username)+'</h2><p>'+new Date((selected.end_time||0)*1000).toLocaleString("tr-TR")+' · '+esc(selected.time_class||"chess")+'</p></div>';
 $("moveList").innerHTML="";$("stats").innerHTML="";$("engineStatus").textContent="Analiz için butona dokun. Stockfish 19 cihazında çalışır.";drawBoard();
}
function drawBoard(){
 const c=new Chess();for(let i=0;i<ply;i++)c.move(history[i]);
 const board=c.board();
 $("board").innerHTML=board.flatMap((row,r)=>row.map((p,col)=>'<div class="square '+((r+col)%2?"dark":"light")+'">'+(p?'<span class="piece">'+symbols[p.color][p.type]+'</span>':"")+'</div>')).join("");
 $("moveLabel").textContent=ply===0?"Başlangıç":Math.ceil(ply/2)+". hamle";
 $("prevMove").disabled=ply===0;$("nextMove").disabled=ply===history.length;
 const entry=analysis[ply-1];if(entry){const whiteCp=history[ply-1].color==="w"?entry.afterMoverCp:-entry.afterMoverCp;const pct=100/(1+Math.exp(-Math.max(-100,Math.min(100,whiteCp/180))));$("evalFill").style.height=pct+"%";}
}
$("backBtn").onclick=()=>{$("detail").classList.remove("active");$("home").classList.add("active");};
$("prevMove").onclick=()=>{ply=Math.max(0,ply-1);drawBoard();};$("nextMove").onclick=()=>{ply=Math.min(history.length,ply+1);drawBoard();};
function sacrificeCandidates(){
 const replay=new Chess(),flags=[];
 const values={p:1,n:3,b:3,r:5,q:9,k:100};
 for(const move of history){
  const played=replay.move(move.san);
  const enemyCaptures=replay.moves({verbose:true}).filter(reply=>reply.to===played.to&&reply.captured);
  flags.push(values[played.piece]>=3&&enemyCaptures.length>0);
 }
 return flags;
}
$("analyzeBtn").onclick=async()=>{
 if(!history.length)return;
 $("analyzeBtn").disabled=true;$("engineStatus").textContent="Stockfish 19 tüm pozisyonları inceliyor. Telefonun işlem gücüne göre biraz sürebilir.";
 try{
  const moves=history.map(m=>m.from+m.to+(m.promotion||""));
  const sacrifices=sacrificeCandidates().map(v=>v?"1":"0");
  const depth=Number($("depthSelect").value);
  const result=await new Promise((resolve,reject)=>{const id="cb"+(++seq);callbacks[id]={resolve,reject};Android.analyzeGame(moves.join(","),sacrifices.join(","),depth,id);});
  if(!Array.isArray(result)||result.length!==history.length)throw Error("Analiz verisi eksik veya motor yanıtı geçersiz.");
  analysis=result;renderAnalysis();
  $("engineStatus").textContent="Analiz tamamlandı · Stockfish 19 · Derinlik "+depth+" · "+result.length+" hamle";
 }catch(e){$("engineStatus").textContent="Analiz hatası: "+e.message;}
 finally{$("analyzeBtn").disabled=false;}
};
function renderAnalysis(){
 const meColor=selected.white?.username?.toLowerCase()===username.toLowerCase()?"w":"b";
 const counts=Object.fromEntries(Object.keys(categories).map(k=>[k,0]));
 analysis.forEach((a,i)=>{if(history[i].color===meColor)counts[a.category]=(counts[a.category]||0)+1;});
 $("stats").innerHTML=Object.entries(categories).map(([key,c])=>'<div class="stat stat-'+key+'"><span class="stat-icon">'+c.icon+'</span><b>'+counts[key]+'</b><small>'+c.label+'</small></div>').join("");
 $("moveList").innerHTML=analysis.map((a,i)=>{
  const move=history[i],cat=categories[a.category]||categories.good;
  const side=move.color==="w"?"Beyaz":"Siyah";
  return '<button class="move-row" data-ply="'+(i+1)+'"><span class="num">'+(Math.floor(i/2)+1)+(move.color==="w"?".":"…")+'</span><span class="side">'+side+'</span><span class="san">'+esc(move.san)+'</span><span class="move-tag '+a.category+'">'+cat.icon+' '+cat.label+'</span></button>';
 }).join("");
 document.querySelectorAll(".move-row").forEach(el=>el.onclick=()=>{ply=Number(el.dataset.ply);drawBoard();});
}
