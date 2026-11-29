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
  var p=player.parentElement;
  while(p&&p!==document.documentElement){p.setAttribute('data-rw-keep','1');p=p.parentElement;}
  var css='html,body{background:#000!important;margin:0!important;padding:0!important;overflow:hidden!important}'+
    'body *:not([data-rw-keep]):not([data-rw-player]):not([data-rw-player] *){display:none!important}'+
    '[data-rw-keep]{display:block!important;margin:0!important;padding:0!important;max-width:none!important;'+
      'width:100%!important;height:auto!important;min-height:0!important;position:static!important;transform:none!important;'+
      'background:#000!important;border:0!important;box-shadow:none!important}'+
    '[data-rw-player]{display:block!important;width:100vw!important;height:56.25vw!important;'+
      'max-height:100vh!important;position:relative!important;margin:0!important;border:0!important}'+
    '[data-rw-player] video,[data-rw-player] iframe{width:100%!important;height:100%!important}';
  var st=document.createElement('style'); st.id='rw-style'; st.textContent=css;
  (document.head||document.documentElement).appendChild(st);
  window.scrollTo(0,0);
  return 'ok';
})($on)
"""

    /** Reads the playing position (only works when the video is on the page itself). */
    const val GET_POS = "(function(){var v=document.querySelector('video');return v&&v.currentTime>0?v.currentTime:-1})()"

    fun setPos(sec: Double) = """
(function(){var t=$sec,n=0,i=setInterval(function(){var v=document.querySelector('video');
 if(v&&v.readyState>0){if(Math.abs(v.currentTime-t)>3)v.currentTime=t;clearInterval(i);}
 if(++n>60)clearInterval(i);},500);})()
"""
}
