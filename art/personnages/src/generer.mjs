import {mkdirSync,writeFileSync,readFileSync,existsSync} from 'node:fs'
import {fileURLToPath} from 'node:url'
import {anime,groupe,ovale,scene} from './formes.mjs'
import {tete,dos,corps,pied,bras,accents} from './dessin.mjs'

process.chdir(fileURLToPath(new URL('../',import.meta.url)))
const raw='../../android/app/src/main/res/raw/'
for(const dossier of ['lottie','svg','png','preview/gif'])mkdirSync(dossier,{recursive:true})
const poses={
  repos:['Repos',108,0], parle:['Parle',48,59], content:['Content',66,31],
  fete:['Fête',72,39], etonne:['Étonné',54,23], triste:['Triste, puis encourage',90,51],
  reflechit:['Réfléchit',96,48], salut:['Salut',60,28], niveau:['Passage de niveau',84,54]
}

function construire(nom,etat,f,n) {
  const temps=p=>Math.round((n-1)*p/100)
  const cycle=(dates,vals)=>anime(dates.map((t,i)=>[temps(t),vals[i]]))
  const fete=etat==='fete', niveau=etat==='niveau'
  const fort=fete||niveau?1.4:1
  // Translation verticale du bassin, étirement du torse, inclinaison et hochement.
  const [instants,saut,hauteur,angle,hoche]=({
    repos:[[0,26,54,76,100],[0,0,0,0,0],[100,103,99,102,100],[0,-2,0,2,0],[0,-2,1,-1,0]],
    parle:[[0,17,29,44,58,75,88,100],[0,0,0,0,0,0,0,0],[100,103,101,99,103,102,100,100],[0,-3,-1,1,3,1,-1,0],[0,-4,0,2,-3,1,2,0]],
    salut:[[0,18,39,61,83,100],[0,0,0,0,0,0],[100,103,99,102,99,100],[-2,-5,-2,-5,-1,-2],[0,-3,0,-2,1,0]],
    content:[[0,15,32,55,77,100],[0,0,0,0,0,0],[100,96,103,98,102,100],[0,-2,-5,1,4,0],[0,3,-4,1,-2,0]],
    fete:[[0,18,37,48,63,79,91,100],[0,0,-18,-15,0,-10,0,0],[100,91,99,99,92,101,97,100],[0,3,-4,-3,1,4,1,0],[0,6,0,-1,5,0,2,0]],
    etonne:[[0,10,23,39,58,75,100],[0,0,-4,0,0,0,0],[100,95,104,101,100,102,100],[0,0,-2,1,0,3,0],[0,4,-5,0,2,0,0]],
    triste:[[0,27,42,64,78,100],[0,0,0,0,0,0],[99,96,97,102,101,99],[-4,-6,-3,4,3,-4],[2,5,4,-3,0,2]],
    reflechit:[[0,20,45,63,83,100],[0,0,0,0,0,0],[100,102,101,99,101,100],[0,6,6,-3,-3,0],[0,-1,-2,1,0,0]],
    niveau:[[0,13,35,48,63,80,100],[0,0,-16,0,0,0,0],[100,93,100,95,102,101,100],[0,-3,1,2,-2,1,0],[0,4,0,3,0,0,0]]
  })[etat]
  const m={etat,f,fort,cycle,temps,tete:{a:[160,186],r:cycle(instants,angle.map(v=>v*(f?1:-1))),
    p:cycle(instants,hoche.map(v=>[160,v+186]))}}
  const amplitudes=hauteur.map(v=>[100+(100-v)*.36,v])
  const taille=f ? .94 : .96
  return scene(nom,n,[
    groupe('Ombre',{a:[160,295],o:21,s:cycle(instants,saut.map(v=>[100+v*1.6,100+v]))},
      ovale(160,295,91,10,'6E4863')),
    groupe('Personnage',{a:[160,296],s:[100*taille,100*taille],p:cycle(instants,saut.map(v=>[160,v+296]))},
      dos(m),pied(m,-1),pied(m,1),
      groupe('Respiration',{a:[160,272],s:cycle(instants,amplitudes)},
        corps(m),tete(m),bras(m,-1),bras(m,1))),
    ...accents(m)])
}
const donnees=[]
for(const perso of ['fennec','herisson']){
  for(const [etat,[titre,n,pose]] of Object.entries(poses)){
    if(perso==='herisson'&&etat==='niveau') continue
    const nom=perso+'_'+etat, fichier=nom+'.json'
    const animation=construire(nom,etat,perso==='fennec',n)
    const json=JSON.stringify(animation)
    const courant=existsSync(raw+fichier)?readFileSync(raw+fichier,'utf8'):null
    if(courant!==null&&courant!==json&&(!existsSync('lottie/'+fichier)||courant!==readFileSync('lottie/'+fichier,'utf8')))
      throw Error('Ressource Android différente, préservée : '+fichier)
    if(courant!==json)writeFileSync(raw+fichier,json)
    writeFileSync('lottie/'+fichier,json)
    donnees.push({nom,perso,etat,titre,pose:Math.round((n-1)*pose/100),animation})
  }
}
// L'inclusion comme script rend possible le double-clic hors ligne sans XHR.
writeFileSync('preview/donnees.js','window.personnages='+JSON.stringify(donnees))
console.log(donnees.length+' compositions générées et copiées dans raw.')
