import {readFileSync as lire,writeFileSync as ecrire,rmSync,mkdtempSync} from 'node:fs'
import {resolve,join} from 'node:path'
import {pathToFileURL,fileURLToPath} from 'node:url'
import {spawnSync} from 'node:child_process'
import {createHash} from 'node:crypto'
import {strict as assert} from 'node:assert'
process.chdir(fileURLToPath(new URL('../',import.meta.url)))
const catalogue=JSON.parse(lire('preview/donnees.js','utf8').split('window.personnages=')[1])
const mini=process.argv.includes('--rapide')
const filtre=process.argv.find(s=>s.startsWith('--nom='))?.slice(6)||''
const chrome=process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'
const tmp=mkdtempSync(resolve('.rendus-'))
const env={...process.env,TMP:tmp,TEMP:tmp,TMPDIR:tmp}
const html=join(tmp,'test.html')
function lancer(cmd,args,input){
  const res=spawnSync(cmd,args,{input,env,windowsHide:true,maxBuffer:160000000,timeout:30000})
  if(res.error)throw res.error
  if(res.status!==0)throw Error(cmd+' '+res.status+' '+res.stderr)
  return res.stdout.toString()
}
const resultats=[]
try{
  for(const {nom,pose,animation} of catalogue.filter(v=>v.nom.includes(filtre))){
    const source=lire('lottie/'+nom+'.json','utf8')
    assert.deepEqual(JSON.parse(source),animation)
    ecrire(html,`<!doctype html><meta charset="utf-8"><body><script src="../preview/vendor/lottie.min.js"></script>
    <script src="../src/rendu.js"></script><script>
    try {const resultat=rendre(${source},${pose},${mini})
      document.body.textContent=JSON.stringify(resultat)
    } catch(e){document.body.textContent='Erreur : '+e.stack}
    </script>`)
    const sortie=lancer(chrome,['--headless=new','--disable-background-networking','--disable-sync',
      '--disable-component-update','--no-default-browser-check','--no-first-run','--disable-extensions',
      '--disable-breakpad','--disable-crash-reporter','--disable-gpu','--no-proxy-server',
      ...(process.argv.includes('--conteneur')?['--no-sandbox']:[]),
      '--host-resolver-rules=MAP * ~NOTFOUND','--user-data-dir='+join(tmp,'profil'),
      '--disk-cache-dir='+join(tmp,'cache'),'--dump-dom',pathToFileURL(html).href])
    const contenu=sortie.match(/<body>([\s\S]*?)<\/body>/)?.[1]
    if(!contenu?.startsWith('{'))throw Error((contenu||sortie).slice(-600))
    const {png,svg,frames,...stat}=JSON.parse(contenu.replaceAll('&lt;','<').replaceAll('&gt;','>').replaceAll('&amp;','&'))
    ecrire('png/'+nom+'.png',Buffer.from(png,'base64'))
    ecrire('svg/'+nom+'.svg',svg+'\n')
    console.log(nom,stat.visibles+'/'+stat.n,'raccord='+stat.delta,'marge='+stat.marge+'px')
    assert.equal(stat.visibles,animation.op)
    assert.equal(stat.visibles72,animation.op)
    assert.equal(stat.svgOK,animation.op)
    assert.equal(stat.delta+stat.delta72,0)
    assert(stat.marge>0)
    resultats.push({nom,sha256:createHash('sha256').update(source).digest('hex'),pose,...stat})
    if(!mini){
      const input=Buffer.concat(frames.map(f=>Buffer.from(f,'base64')))
      lancer('ffmpeg',['-v','error','-y','-f','image2pipe','-c:v','png','-framerate','30','-i','pipe:0',
        '-filter_complex','[0:v]split[a][b];[a]palettegen=reserve_transparent=1[p];[b][p]paletteuse=dither=bayer:bayer_scale=4:alpha_threshold=80',
        '-loop','0','preview/gif/'+nom+'.gif'],input)
    }
  }
  if(!mini&&!filtre)ecrire('preview/controles.json',JSON.stringify(resultats,null,2)+'\n')
}finally{
  // Unique répertoire créé par mkdtempSync directement dans art/personnages.
  assert(tmp.startsWith(resolve('.rendus-')))
  rmSync(tmp,{recursive:true,maxRetries:12,retryDelay:200})
}
