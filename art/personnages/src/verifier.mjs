import {readFileSync as lire,writeFileSync as ecrire,readdirSync} from 'node:fs'
import {fileURLToPath} from 'node:url'
import {createHash} from 'node:crypto'
import {execFileSync} from 'node:child_process'
import {strict as assert} from 'node:assert'

process.chdir(fileURLToPath(new URL('../',import.meta.url)))
const catalogue=JSON.parse(lire('preview/donnees.js','utf8').slice('window.personnages='.length))
const rapport=JSON.parse(lire('preview/controles.json','utf8'))
const types=new Set(['gr','tr','sh','el','fl','st'])
const interdits=['x','ef','tt','td','masksProperties','refId','tm','chars','fonts','tgs']
const attendus=new Set()
for(const animal of ['fennec','herisson']){
  for(const etat of ['repos','parle','content','fete','etonne','triste','reflechit','salut'])
    attendus.add(animal+'_'+etat)
}
attendus.add('fennec_niveau')
assert.deepEqual(new Set(catalogue.map(v=>v.nom)),attendus)
assert.equal(catalogue.length,attendus.size)
assert.equal(rapport.length,attendus.size)
assert.deepEqual(readdirSync('lottie').sort(),Array.from(attendus,n=>n+'.json').sort())

// Sous-ensemble du format Bodymovin utilisé par le dessin, y compris les clés de morphing.
function controler(obj,n) {
  if(typeof obj==='number')assert(Number.isFinite(obj))
  if(Array.isArray(obj)){for(const enfant of obj)controler(enfant,n);return}
  if(!obj||typeof obj!=='object')return
  for(const cle of interdits) {
    // x numérique des poignées de Bézier temporelles, jamais une expression.
    if(cle==='x'&&typeof obj.x==='number'&&typeof obj.y==='number')continue
    assert(!Object.hasOwn(obj,cle),'Propriété interdite : '+cle)
  }
  if('ty' in obj)assert(types.has(obj.ty)||obj.ty===4&&obj.shapes,'Type inconnu '+obj.ty)
  if('ddd' in obj)assert.equal(obj.ddd,0)
  if('bm' in obj)assert.equal(obj.bm,0)
  if('v' in obj&&Array.isArray(obj.v)){
    assert.equal(obj.v.length,obj.i.length)
    assert.equal(obj.v.length,obj.o.length)
    for(const p of [...obj.v,...obj.i,...obj.o])assert(p.length===2&&p.every(Number.isFinite))
  }
  if(obj.a===1){
    const cles=obj.k
    assert.equal(cles[0].t,0)
    assert.equal(cles.at(-1).t,n-1)
    for(let i=1;i<cles.length;i++){
      const av=cles[i-1],ap=cles[i]
      assert(ap.t>av.t&&Number.isInteger(ap.t))
      assert.deepEqual(av.e,ap.s)
      if(av.s[0]?.v)assert.equal(av.s[0].v.length,ap.s[0].v.length)
    }
  }
  for(const valeur of Object.values(obj))controler(valeur,n)
}

const lignes=[],poids=[]
let images=0,duree=0
for(const {nom,animation,pose,titre} of catalogue){
  assert.match(nom,/^[a-z][a-z0-9_]+$/)
  const json=lire('lottie/'+nom+'.json')
  assert(json.length<150000)
  assert(json.equals(lire('../../android/app/src/main/res/raw/'+nom+'.json')))
  assert.deepEqual(JSON.parse(json),animation)
  const {ip,op,fr,layers,assets,w,h}=animation
  assert.deepEqual([ip,fr,w,h,assets],[0,30,320,320,[]])
  assert(op>1&&Number.isInteger(op)&&pose>=0&&pose<op)
  assert(layers.length>0&&layers.every(l=>l.ty===4&&l.op===op&&l.ip===0))
  controler(animation,op)
  const r=rapport.find(v=>v.nom===nom)
  assert.equal(r.sha256,createHash('sha256').update(json).digest('hex'))
  assert.equal(r.version,'5.13.0')
  assert.deepEqual([r.n,r.visibles,r.visibles72,r.svgOK,r.changements,r.pose],[op,op,op,op,op-1,pose])
  assert.equal(r.delta+r.delta72,0)
  assert(r.marge>0)
  const png=lire('png/'+nom+'.png'),svg=lire('svg/'+nom+'.svg'),gif='preview/gif/'+nom+'.gif'
  assert.equal(png.toString('hex',0,8),'89504e470d0a1a0a')
  assert.deepEqual([png.readUInt32BE(16),png.readUInt32BE(20),png[25]],[640,640,6])
  assert(svg.toString().startsWith('<svg ')&&!/<(text|image|script|animate)|NaN|Infinity|file:/.test(svg))
  const sortie=execFileSync('ffmpeg',['-v','error','-xerror','-i',gif,'-pix_fmt','rgba','-fps_mode','passthrough',
    '-f','framemd5','-'],{encoding:'utf8',windowsHide:true})
  const hashes=sortie.split(/\r?\n/).filter(s=>s.startsWith('0,')).map(s=>s.split(',').pop().trim())
  assert(sortie.includes('200x200'))
  assert.equal(hashes.length,op)
  assert.equal(hashes[0],hashes.at(-1),nom+' GIF')
  assert(lire(gif).includes('NETSCAPE2.0'))
  images+=op
  duree+=op/fr
  poids.push(json.length)
  lignes.push('| '+[titre,'`'+nom+'`',op,(op/fr).toFixed(1).replace('.',','),pose,json.length,png.length,svg.length,lire(gif).length].join(' | ')+' |')
}

const total=poids.reduce((a,b)=>a+b,0)
const resume=[
  '17 JSON · 30 i/s · '+duree.toFixed(1).replace('.',',')+' s · '+Math.min(...poids)+'–'+Math.max(...poids)+' octets · total '+total+' octets',
  'Chrome / lottie-web 5.13.0 · '+images+'/'+images+' images à 72 px, 200 px et en SVG',
  'Raccords · 0 différence RGBA à 72 et 200 px · 17/17 GIF décodés et raccordés',
  '17 PNG RGBA · 17 SVG · 17 copies Android identiques · 0 type interdit'
].join('\n')
const doc=lire('LISEZMOI.md','utf8')
const contenu=doc.replace(/<!-- mesures -->[\s\S]*?<!-- fin -->/,[
  '<!-- mesures -->',
  '| État | Nom sans extension | Images | Durée (s) | Pose fixe | JSON (o) | PNG (o) | SVG (o) | GIF (o) |',
  '|---|---|---:|---:|---:|---:|---:|---:|---:|',
  ...lignes,'','```text',resume,'```','<!-- fin -->'
].join('\n'))
if(process.argv.includes('--doc'))ecrire('LISEZMOI.md',contenu)
else assert.equal(contenu,doc,'Mettre à jour les mesures avec --doc')
console.log(resume)
