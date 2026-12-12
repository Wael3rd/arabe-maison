// Ce code est exécuté dans un document local éphémère par Chrome sans fenêtre.
function rendre(data,pose,mini) {
  const erreurs=[]
  window.onerror=message=>erreurs.push(message)
  const n=data.op
  function lecteur(renderer,taille){
    const wrapper=document.createElement('div')
    wrapper.style.cssText='width:'+taille+'px;height:'+taille+'px'
    document.body.append(wrapper)
    const anim=lottie.loadAnimation({container:wrapper,renderer,loop:false,autoplay:false,
      animationData:structuredClone(data),rendererSettings:{dpr:1}})
    for (const nom of ['error','data_failed']) anim.addEventListener(nom,()=>erreurs.push(nom))
    if(!anim.isLoaded)throw Error('Composition non chargée')
    return {anim,el:wrapper.querySelector(renderer)}
  }
  const {anim,el}=lecteur('canvas',200)
  const ctx=el.getContext('2d',{willReadFrequently:true})
  const petit=lecteur('canvas',72)
  const vecto=lecteur('svg',200)
  const frames=[]
  let debut72, delta72=0, visibles72=0, svgOK=0
  let marge=200, delta=0, premier, precedent, changements=0, visibles=0
  for(let t=0;t<n;t++){
    petit.anim.goToAndStop(t,true)
    const petitPixels=petit.el.getContext('2d').getImageData(0,0,72,72).data
    let alpha=0
    for(let i=3;i<petitPixels.length;i+=4) if(petitPixels[i]) alpha++
    if(alpha>580)visibles72++
    if(t===0)debut72=petitPixels
    if(t===n-1)for(let i=0;i<petitPixels.length;i++) if(petitPixels[i]!==debut72[i])delta72++
    vecto.anim.goToAndStop(t,true)
    if(vecto.el.querySelectorAll('path[d]').length>40&&!/NaN|Infinity/.test(vecto.el.outerHTML))svgOK++
    anim.goToAndStop(t,true)
    const pixels=ctx.getImageData(0,0,200,200).data
    let count=0, change=false
    for(let i=3;i<pixels.length;i+=4){
      if(pixels[i]>0){
        const x=(i>>2)%200, y=(i/800)|0
        marge=Math.min(marge,x,199-x,y,199-y)
        count++
      }
      if(precedent&&!change) for(let j=i-3;j<=i;j++) if(pixels[j]!==precedent[j])change=true
    }
    if(t===0)premier=pixels
    if(t===n-1)for(let i=0;i<pixels.length;i++) if(pixels[i]!==premier[i])delta++
    if(count>4500)visibles++
    if(change)changements++
    precedent=pixels
    if(!mini)frames.push(el.toDataURL().split(',')[1])
  }
  anim.destroy()
  petit.anim.destroy()
  vecto.anim.destroy()
  const hd=lecteur('canvas',640)
  hd.anim.goToAndStop(pose,true)
  const png=hd.el.toDataURL().split(',')[1]
  hd.anim.destroy()
  const vectoriel=lecteur('svg',640)
  vectoriel.anim.goToAndStop(pose,true)
  const svg=vectoriel.el
  svg.removeAttribute('style')
  svg.setAttribute('width','640')
  svg.setAttribute('height','640')
  svg.querySelectorAll('defs').forEach(el=>el.remove())
  svg.querySelectorAll('[clip-path]').forEach(el=>el.removeAttribute('clip-path'))
  const xml=new XMLSerializer().serializeToString(svg)
  vectoriel.anim.destroy()
  if(erreurs.length)throw Error(erreurs.join(','))
  return {version:lottie.version,n,visibles,visibles72,svgOK,changements,delta,delta72,marge,frames,png,svg:xml}
}
