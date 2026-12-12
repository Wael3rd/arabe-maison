// Petit vocabulaire de dessin. Les coordonnées sont absolues dans un carré de 320.
const fixe = k => k?.a === 1 ? k : {a:0,k}
const vect = v => Array.isArray(v) ? v : [v]
const couleur = hex => fixe([...hex.match(/../g).map(h=>+(parseInt(h,16)/255).toFixed(4)),1])

// Les clés portent des numéros d'image, y compris le retour à l'image initiale.
export function anime(cles, courbe=.38) {
  return {a:1,k:cles.map(([t,val],i)=>({
    t,s:vect(val),...(i+1===cles.length ? {} : {
      e:vect(cles[i+1][1]),o:{x:courbe,y:0},i:{x:1-courbe,y:1}
    })
  }))}
}
export function transfo({a=[0,0],p=a,s=[100,100],r=0,o=100}={}) {
  return {a:fixe(a),p:fixe(p),s:fixe(s),r:fixe(r),o:fixe(o)}
}
export function groupe(nm,params,...dessin) {
  const it=dessin.flat(Infinity).filter(Boolean).reverse()
  return {ty:'gr',nm,it:[...it,{ty:'tr',...transfo(params)}]}
}
const arrondi = v => +v.toFixed(2)
function trace(d) {
  const mots=d.match(/[MLQCZ]|-?\d+(?:\.\d+)?/g)
  const v=[],i=[],o=[]
  let index=0, c=false
  function point(){return [+mots[index++],+mots[index++]]}
  const vers = (a,b,f=1) => a.map((n,j)=>arrondi((b[j]-n)*f))
  while(index<mots.length) {
    const cmd=mots[index++]
    if(cmd==='Z'){c=true; break}
    if(!'MLQC'.includes(cmd)) throw Error(d)
    const b=point(), k=cmd==='C'?point():b, fin='QC'.includes(cmd)?point():b
    let entree=[0,0]
    if('QC'.includes(cmd)){
      const f=cmd==='Q'?2/3:1
      o[v.length-1]=vers(v.at(-1),b,f)
      entree=vers(fin,k,f)
    }
    v.push(fin);i.push(entree);o.push([0,0])
  }
  if(c && String(v[0])===String(v.at(-1))){
    v.pop();i[0]=i.pop();o.pop()
  }
  return {v,i,o,c}
}
function forme(obj,fill,stroke,w) {
  const it=[obj]
  if(stroke) it.push({ty:'st',c:couleur(stroke),o:fixe(100),w:fixe(w),lc:2,lj:2,ml:4})
  if(fill) it.push({ty:'fl',c:couleur(fill),o:fixe(100),r:1})
  it.push({ty:'tr',...transfo()})
  return {ty:'gr',it}
}
export const chemin=(d,fill,stroke,w=3.6)=>forme({
  ty:'sh',ks: typeof d==='string' ? fixe(trace(d)) : anime(d.map(([t,path])=>[t,trace(path)]),.28)
},fill,stroke,w)
export const trait=(d,c,w)=>chemin(d,null,c,w)
export const ovale=(x,y,rx,ry,c,b,w=3.6)=>forme({
  ty:'el',p:fixe([x,y]),s:fixe([2*rx,2*ry]),d:1
},c,b,w)
export const miroir=(x,forme)=>groupe('Reflet',{a:[x,0],s:[-100,100]},forme)
export function scene(nom,n,formes) {
  return {v:'5.13.0',fr:30,ip:0,op:n,w:320,h:320,nm:nom,ddd:0,assets:[],
    layers:[{ddd:0,ind:1,ty:4,nm:nom,sr:1,ks:transfo(),ao:0,
      shapes:formes.filter(Boolean).reverse(),ip:0,op:n,st:0,bm:0}]}
}
