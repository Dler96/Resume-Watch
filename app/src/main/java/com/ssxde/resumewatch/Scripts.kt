package com.ssxde.resumewatch

/** JavaScript run inside the loaded page (only changes how the page looks). */
object Scripts {

    /** Collects this site's episode links → JSON [{n, t, h}]. */
    const val EPISODES = """
(function(){
  var re=/(?:episode|episod|eps|ep|tập|bölüm|capitulo|cap)\s*[-_.:#]?\s*(\d{1,4})(?!\d)/i;
  var out=[],seen={},as=document.querySelectorAll('a[href]');
  for(var i=0;i<as.length;i++){
    var a=as[i],h=a.href||'',t=(a.textContent||'').replace(/\s+/g,' ').trim();
    if(!h||h.indexOf('http')!==0||a.host!==location.host) continue;
    var m=t.match(re)||h.match(re),n=null;
    if(m) n=parseInt(m[1],10);
    else if(/^\d{1,4}$/.test(t)){
      var ctx=(h+' '+(a.className||'')+' '+((a.parentElement&&a.parentElement.className)||'')+' '+
               ((a.closest&&a.closest('[class*=ep],[id*=ep],[class*=Ep]'))?'ep':''));
      if(/ep|episode|watch|chapter/i.test(ctx)) n=parseInt(t,10);
    }
    if(n===null||isNaN(n)||seen[n]) continue;
    seen[n]=1; out.push({n:n,t:t.slice(0,50),h:h});
  }
  out.sort(function(x,y){return x.n-y.n});
  return JSON.stringify(out);
})()
"""

    /** Player view ON/OFF: hides everything except the video player. */
    fun focus(on: Boolean) = """
(function(on){
  var old=document.getElementById('rw-style'); if(old) old.remove();
  document.querySelectorAll('[data-rw-keep]').forEach(function(e){e.removeAttribute('data-rw-keep')});
  document.querySelectorAll('[data-rw-player]').forEach(function(e){e.removeAttribute('data-rw-player')});
  if(!on) return 'off';
  var best=null,area=0;
  document.querySelectorAll('video,iframe').forEach(function(e){
    var r=e.getBoundingClientRect(),a=r.width*r.height;
    var s=(e.src||'')+' '+(e.id||'')+' '+(e.className||'');
    if(e.tagName==='IFRAME'&&a<40000) return;
    if(/(^|[\/._-])ads?([\/._-]|$)|banner|doubleclick|googlesyndication|popads|adsterra/i.test(s)) return;
    if(a>area){area=a;best=e;}
  });
  if(!best) return 'none';
  var player=best;
  if(best.tagName==='VIDEO'){
    var c=best.closest('[class*=player],[id*=player],[class*=plyr],[class*=jw],[class*=video-js],[class*=vjs]');
    player=c||best.parentElement||best;
  }
  player.setAttribute('data-rw-player','1');
  var br=best.getBoundingClientRect(), ratio=(br.width>0&&br.height>0)?br.height/br.width:0.5625;
  if(best.tagName==='VIDEO'&&best.videoWidth>0) ratio=best.videoHeight/best.videoWidth;
  var ph=Math.min(window.innerHeight, Math.round(window.innerWidth*ratio));
  var p=player.parentElement;
  while(p&&p!==document.documentElement){p.setAttribute('data-rw-keep','1');p=p.parentElement;}
  var css='html,body{background:#000!important;margin:0!important;padding:0!important;overflow:hidden!important}'+
    'body *:not([data-rw-keep]):not([data-rw-player]):not([data-rw-player] *){display:none!important}'+
    '[data-rw-keep]{display:block!important;margin:0!important;padding:0!important;max-width:none!important;'+
      'width:100%!important;height:auto!important;min-height:0!important;position:static!important;transform:none!important;'+
      'background:#000!important;border:0!important;box-shadow:none!important}'+
    '[data-rw-player]{display:block!important;width:100vw!important;height:'+ph+'px!important;'+
      'max-height:100vh!important;position:relative!important;margin:0!important;border:0!important}'+
    '[data-rw-player] video,[data-rw-player] iframe{width:100%!important;height:100%!important}';
  var st=document.createElement('style'); st.id='rw-style'; st.textContent=css;
  (document.head||document.documentElement).appendChild(st);
  window.scrollTo(0,0);
  return 'ok';
})($on)
"""

    /**
     * Reads the site's episode buttons (links OR plain buttons like "EP8") and which one is
     * highlighted as playing. → JSON {a: activeEpisode or -1, e: [{n, h}]} (h = link, "" = click it)
     */
    const val STATE = """
(function(){
  var re=/^(?:ep|eps|episode|episod|e|tập|bölüm)\s*[.:#-]?\s*(\d{1,4})$/i, num=/^\d{1,4}$/;
  var els=document.querySelectorAll('a,button,[role=button],li,div,span');
  var map={},items=[];
  for(var i=0;i<els.length;i++){
    var e=els[i]; if(e.children.length>3) continue;
    var t=(e.textContent||'').replace(/\s+/g,' ').trim(); if(!t||t.length>14) continue;
    var m=t.match(re),n=null;
    if(m) n=parseInt(m[1],10);
    else if(num.test(t)&&e.closest('[class*=ep],[id*=ep],[class*=Ep],[class*=pisode],[id*=pisode]')) n=parseInt(t,10);
    if(n===null||isNaN(n)||map[n]) continue;
    var el=e.closest('a,button,[role=button],li')||e;
    var an=el.tagName==='A'?el:(el.querySelector('a[href]')||el.closest('a[href]')); if(an) el=an;
    if(el.tagName==='A'&&el.host&&el.host!==location.host) continue;
    map[n]=el; items.push(n);
  }
  window.__rwEps=map;
  function flagged(el){
    for(var k=0,x=el;k<3&&x&&x!==document.body;k++,x=x.parentElement){
      var c=(typeof x.className==='string'?x.className:'')+' '+(x.getAttribute('aria-current')||'')+' '+
            (x.getAttribute('aria-selected')||'')+' '+(x.getAttribute('data-active')||'')+' '+(x.getAttribute('data-state')||'');
      if(/(^|[\s_-])(active|current|selected|playing|is-active|on|checked)([\s_-]|$)|\btrue\b|\bpage\b/i.test(c)) return true;
    }
    return false;
  }
  var active=-1,i2;
  for(i2=0;i2<items.length;i2++){ if(flagged(map[items[i2]])){active=items[i2];break;} }
  if(active<0&&items.length>2){
    var cnt={},key={};
    items.forEach(function(n){var cs=getComputedStyle(map[n]);var k=cs.backgroundColor+'|'+cs.backgroundImage+'|'+cs.color+'|'+cs.borderColor;key[n]=k;cnt[k]=(cnt[k]||0)+1;});
    var uniq=items.filter(function(n){return cnt[key[n]]===1;});
    if(uniq.length===1) active=uniq[0];
  }
  items.sort(function(a,b){return a-b});
  return JSON.stringify({a:active,e:items.map(function(n){var el=map[n];
    return {n:n,h:(el.tagName==='A'&&el.href&&el.href.indexOf('http')===0&&!/#$/.test(el.href))?el.href:''};})});
})()
"""

    /** Presses the site's own episode button. */
    fun click(n: Int) = """
(function(n){var e=window.__rwEps&&window.__rwEps[n];
 if(!e) return 'none'; try{e.scrollIntoView({block:'center'});}catch(x){} e.click(); return 'ok';})($n)
"""

    /** Removes invisible click-traps and full-screen ad frames ("Close / OK / Download"). */
    const val CLEAN = """
(function () {
  if (window.__skCleaner) return;
  window.__skCleaner = true;

  const KNOWN_IDS = ['safePopupArea', 'popupOverlay', 'clickOverlay'];

  function z(e, cs) { const v = parseInt(cs.zIndex, 10); return isNaN(v) ? 0 : v; }

  function isTransparent(cs) {
    const bg = cs.backgroundColor;
    return (bg === 'transparent' || /rgba\(.*,\s*0(\.0+)?\)$/.test(bg) || /rgba\(\s*0,\s*0,\s*0,\s*0\.[0-3]/.test(bg)) &&
      (cs.backgroundImage === 'none' || cs.backgroundImage === '');
  }

  function hasContent(e) {
    return !!((e.innerText || '').trim() || e.querySelector('img,video,canvas,svg,input,button,select,textarea'));
  }

  function foreignFrame(f) {
    const src = f.getAttribute('src') || '';
    if (!src || src === 'about:blank') return true;
    try { return new URL(src, location.href).host !== location.host; } catch (e) { return true; }
  }

  function sweep() {
    let removed = 0;
    const vw = window.innerWidth, vh = window.innerHeight;
    for (const id of KNOWN_IDS) {
      const k = document.getElementById(id);
      if (k) { k.remove(); removed++; }
    }
    const els = document.querySelectorAll('body div, body a, body span, body ins, body iframe, html > iframe, html > div');
    for (const e of els) {
      if (!e.isConnected) continue;
      const cs = getComputedStyle(e);
      if (cs.position !== 'fixed' && cs.position !== 'absolute') continue;
      if (cs.pointerEvents === 'none' && e.tagName !== 'IFRAME') continue;
      const r = e.getBoundingClientRect();
      if (r.width < vw * 0.8 || r.height < vh * 0.8) continue; // only things covering the screen
      const zi = z(e, cs);
      if (e.tagName === 'IFRAME') {
        // full-screen ad frame on top of everything
        if (zi >= 100000 && foreignFrame(e)) { e.remove(); removed++; }
        continue;
      }
      const opacity = parseFloat(cs.opacity);
      if (zi >= 1000 && (opacity < 0.1 || (isTransparent(cs) && !hasContent(e)))) {
        e.remove();
        removed++;
      }
    }
    // the page often locks scrolling while a trap is up
    if (removed) {
      document.documentElement.style.removeProperty('overflow');
      if (document.body) document.body.style.removeProperty('overflow');
    }
    return removed;
  }

  let total = 0;
  function run() {
    const n = sweep();
    if (n) {
      total += n;
    }
  }

  function start() {
    run();
    let ticks = 0;
    const t = setInterval(() => { run(); if (++ticks > 40) clearInterval(t); }, 500); // first 20 s
    let pending = null;
    new MutationObserver(() => {
      if (pending) return;
      pending = setTimeout(() => { pending = null; run(); }, 150);
    }).observe(document.documentElement, { childList: true, subtree: true });
    // last line of defence: just before a click lands, clear any new trap
    document.addEventListener('pointerdown', run, true);
  }

  start();
})();
"""

    /** Reads the playing position (only works when the video is on the page itself). */
    const val GET_POS = "(function(){var v=document.querySelector('video');return v&&v.currentTime>0?v.currentTime:-1})()"

    fun setPos(sec: Double) = """
(function(){var t=$sec,n=0,i=setInterval(function(){var v=document.querySelector('video');
 if(v&&v.readyState>0){if(Math.abs(v.currentTime-t)>3)v.currentTime=t;clearInterval(i);}
 if(++n>60)clearInterval(i);},500);})()
"""
}
