import {groupe as g, chemin as d, ovale as e, trait as l, miroir, anime} from './formes.mjs'

const encre='402435', nuit='282039', miel='FFB044', or='FFDA70', roux='E36A32',
  creme='FFF2CF', lait='FFFBE5', corail='FF8368', rose='BD4250',
  lagon='15C4BD', vert='08747E', eau='78F3D0',
  biscuit='FFCF91', caramel='EA8958', brun='93474A',
  bleu='484586', marine='302D60', iris='7974C1', lilas='B2A6EE'

function oreille({f,cycle,fort},droite) {
  const x=f?105:94, y=f?110:121
  const dessin=f?[
    d('M83 146 C43 132 28 76 31 25 Q32 11 45 15 C96 29 136 67 138 107 Z',miel,encre,4.6),
    d('M34 59 Q31 15 40 17 Q55 18 77 32 Q53 29 52 47 Q36 40 34 59Z',roux),
    d('M74 39 Q107 58 122 90 Q104 65 74 47 Q66 39 74 39Z',or),
    d('M86 134 Q51 110 46 43 Q46 35 54 39 Q99 59 120 108 Z',corail,'AE443A',3.3),
    d('M49 42 Q81 54 107 91 Q68 57 56 65 L50 73 Z','E55654'),
    d('M81 128 Q66 112 62 91 L79 100 Q75 89 78 79 Q96 86 109 111Z',creme)
  ]:[
    e(89,117,25,26,biscuit,encre,4.2),e(89,119,15,16,corail,brun,3),
    d('M75 118 Q81 95 102 112 Q86 109 84 127Z','DC5850')
  ]
  const rot=droite?[0,1,-1,0,0,fort*5,-3,0]:[0,-2,0,-8,3,-2,0,0]
  const forme=g('Oreille',{a:[x,y],r:cycle([0,24,39,45,51,70,78,100],rot)},dessin)
  return droite?miroir(160,forme):forme
}
function queue({cycle,fort}) {
  return g('Queue en panache',{a:[135,266],r:cycle([0,22,54,78,100],[0,-9,4,-6*fort,0])},
    d('M148 273 C110 304 47 282 35 248 Q23 219 41 191 Q45 185 50 193 C63 218 91 199 112 231Z',roux,encre,4.8),
    d('M121 271 Q60 278 46 228 Q97 204 117 243Z',miel),
    d('M73 221 Q89 222 97 231 Q81 228 73 221Z',or),
    d('M40 250 Q25 222 43 192 Q45 188 48 195 Q56 210 75 213 L62 220 L75 232 L56 229 L59 244 L45 237 Z',creme),
    d('M36 224 Q36 210 44 199 L49 206 Q40 214 36 224Z',lait))
}
function piquants({cycle,fort}) {
  const touffe=d('M158 285 Q124 297 101 276 Q71 280 60 262 L73 254 Q41 252 30 225 L47 223 Q20 204 18 174 L38 179 Q15 143 26 119 L44 129 Q34 93 51 71 L69 87 Q69 55 95 39 L109 60 Q121 27 151 19 Q149 31 153 43 Q185 14 216 27 L207 43 Q242 36 261 62 L245 72 Q276 75 289 105 L273 110 Q302 132 301 161 L285 159 Q303 185 294 208 L280 202 Q283 229 263 246 L251 237 Q243 273 204 279Z',bleu,nuit,5)
  return g('Piquants',{a:[160,219],r:cycle([0,28,63,100],[0,-2*fort,2,0])},touffe,
    d('M32 188 Q46 202 63 203 L47 184 Q77 199 97 167 L227 146 Q265 163 280 132 L271 176 L291 169 Q288 187 268 197 L279 198 L264 226 L254 208 Q228 257 209 275 L164 284 L108 273 Q68 279 68 263 L88 251 Q53 251 37 229 L62 226 Q40 213 32 188Z',marine),
    d('M46 120 Q44 97 52 81 L71 96 Q58 95 46 120Z','7974C1'),
    d('M75 86 Q77 61 94 48 L105 68 Q91 64 75 86Z',iris),
    d('M111 73 Q123 38 144 28 L143 46 Q129 47 111 73Z',iris),
    d('M153 57 Q182 27 207 31 L197 44 Q180 39 153 57Z',iris),
    d('M213 54 Q232 44 251 61 L234 66 Q231 57 213 54Z',iris),
    d('M265 91 Q272 89 281 102 L271 106Z',iris),
    d('M34 138 Q44 144 48 161 Q35 154 34 138Z',iris),
    d('M282 129 Q285 137 274 147 Q273 133 282 129Z',iris),
    d('M177 66 Q191 51 209 57 Q206 64 177 66Z',lilas),
    d('M125 71 Q133 56 148 53 Q143 65 125 71Z',lilas),
    d('M252 222 L268 209 Q266 223 252 222Z',iris),
    d('M60 221 Q48 220 44 207Z',iris))
}

function joueFennec() {
  return [
    d('M68 142 Q71 104 118 87 Q126 72 147 69 L144 80 Q167 62 187 73 L175 81 Q205 80 218 98 Q246 109 254 145 L265 141 Q264 158 255 167 L267 171 Q259 189 243 192 C215 230 104 231 75 194 Q57 189 51 173 L64 169 Q53 158 54 141Z',miel,encre,4.8),
    d('M70 154 Q82 108 118 99 Q85 122 91 163Z',roux),
    d('M116 95 Q126 79 141 75 L136 87 Q158 71 177 74 L164 84 Q186 82 198 88 Q175 87 154 99 L157 90 Q133 90 116 95Z',or),
    d('M152 114 Q163 108 169 99 Q179 108 187 107 Q183 120 170 128 Q161 125 152 114Z',or),
    d('M57 148 Q73 155 85 154 C118 151 129 176 153 160 Q169 146 187 161 C211 178 215 145 261 146 L251 166 L262 172 Q255 185 241 190 C215 225 108 231 77 192 Q63 187 56 175 L70 171 Q62 165 57 148Z',creme),
    d('M75 181 Q96 204 132 208 Q113 203 107 197 Q152 216 212 202 Q152 230 92 197Z','FFD797')
  ]
}
function jouesHerisson(){
  return [
    d('M148 96 C105 59 63 103 64 151 L56 145 Q53 160 60 169 L51 171 Q54 187 72 192 C90 226 211 231 241 190 Q258 181 264 163 L252 165 L260 145 L248 150 C247 98 210 57 164 93 L175 78 Q159 79 148 96Z',biscuit,encre,4.8),
    d('M68 146 C71 104 104 83 133 98 Q84 92 68 146Z',creme),
    d('M172 97 Q206 73 231 113 Q203 86 172 97Z',creme),
    d('M62 167 Q80 199 112 199 L196 182 L244 175 Q225 223 136 216 Q82 211 62 185Z',caramel),
    d('M60 174 Q90 183 111 164 C131 142 154 140 179 158 Q214 183 249 171 Q233 212 155 215 Q88 215 60 174Z',creme),
    d('M119 175 Q128 154 154 154 Q168 154 179 171Z',lait)]
}

function oeil(m,side) {
  const {f,etat,cycle}=m
  const x=(f?168:147)+side*(f?38:39),y=f?146:144
  const joie=['content','fete','niveau'].includes(etat), surpris=etat==='etonne', doux=etat==='triste', pense=etat==='reflechit'
  const r=f?17:15, h=f?22:19
  const penche=doux?side*23:pense?side*13:side*5
  const bx=pense?(side===-1?-8:-5):doux?0:surpris?-9:joie?7:0
  const regard=pense?cycle([0,20,48,63,91,100],[[0,0],[5,-5],[5,-5],[-4,-4],[-4,-4],[0,0]]):
    doux?cycle([0,31,64,100],[[0,0],[0,4],[0,0],[0,0]]):
    cycle([0,31,41,70,80,100],[[0,0],[0,0],[side*(surpris?-2:0)+(f?2:-2),-1],[side*(surpris?-2:0)+(f?2:-2),-1],[0,0],[0,0]])
  const irisBas=f?'167F83':'AD4E32'
  const clin=f?[0,62,68,70,76,100]:[0,72,78,80,86,100]
  const paupiere=g('Regard',{p:[x,y]},
    !joie && g('Paupière',{o:cycle(clin,[0,0,100,100,0,0])},l('M-16 0 Q0 4 16 0',encre,5)),
    g('Clignement',{s:joie?[100,100]:cycle(clin,[[100,100],[100,100],[99,0],[99,0],[100,100],[100,100]])},
      joie?l('M-16 5 Q-2 -18 15 4',encre,7):
      [e(0,0,r+4,h+3,'FFFEF3'),g('Iris',{p:regard},
        e(0,0,r,h,nuit),
        d(f?'M-14 7 C-11 24 11 24 14 7 Q0 18 -14 7Z':'M-12 5 C-9 21 9 21 12 5 Q0 15 -12 5Z',irisBas),
        e(-4,-7,5.6,6,'FFFFFF'),e(6,1,2.5,2.5,'FFFFFF')),
      f&&(side===1?d('M7 -18 Q19 -16 25 -24 Q24 -13 14 -9Z',nuit):d('M-7 -18 Q-20 -17 -25 -24 Q-24 -13 -14 -9Z',nuit))])
  )
  return [
    g('Pommette',{p:[x+side*18,173]},e(0,0,15,7,f?'FF9580':'FF9674'),
      f?[l('M-5 2 L-3 -2',rose,1.9),l('M2 2 L4 -2',rose,1.9)]:
        [e(-6,0,2,2,brun),e(0,-3,2,2,brun),e(6,1,2,2,brun)]),
    g('Sourcil',{p:[x,y-(f?32:28)+bx],r:penche},g('Accent',{p:cycle([0,30,58,100],[[0,0],[0,surpris?-5:-3],[0,2],[0,0]])},
      l('M-10 1 Q0 -6 10 0',f?'893637':encre,f?5:6.5))),
    g('Ouverture',{a:[x,y],s:surpris?[114,116]:doux?[97,95]:[100,100]},paupiere)]
}
function bouche({etat,temps,f}) {
  const rond=etat==='etonne', parle=etat==='parle', triste=etat==='triste'
  const rire=['content','fete','niveau'].includes(etat)
  const sourire='M-17 0 Q0 15 17 0'
  const dessin=[]
  if(rond) dessin.push(e(0,8,9,11,encre),e(0,14,5,3,corail))
  else if(parle||rire){
    const cles=parle?[[0,17,1],[9,17,1],[18,18,16],[28,14,8],[35,9,14],[43,15,1],[50,15,1],[59,18,19],[70,19,10],[79,10,14],[89,17,1],[100,17,1]]:[[0,19,17],[34,20,21],[59,19,14],[81,18,19],[100,19,17]]
    const formes=langue=>cles.map(([t,w,ouverture])=>{
      const h=ouverture*.88
      const a=langue?w*.6:w, b=langue?6+h*.59:0
      const top=langue?6+h*.24:7,bas=langue?6+h*.97:6+h
      return [temps(t),'M'+(-a)+' '+b+' C'+(-a*.6)+' '+top+' '+(a*.6)+' '+top+' '+a+' '+b+' C'+(a*.88)+' '+(bas*1.35)+' '+(-a*.88)+' '+(bas*1.35)+' '+(-a)+' '+b+'Z']
    })
    dessin.push(d(formes(false),encre,encre,3.8),g('Langue',{o:anime(cles.map(([t,w,h])=>[temps(t),h<5?0:100]))},d(formes(true),corail)))
  } else if(triste) dessin.push(l([[0,'M-12 6 Q0 -3 12 6'],[temps(32),'M-12 6 Q0 -3 12 6'],[temps(65),sourire],[temps(87),sourire],[temps(100),'M-12 6 Q0 -3 12 6']],encre,4.5))
  else if(etat==='reflechit') dessin.push(l('M-3 5 Q4 0 11 4',encre,4.7))
  else dessin.push(l(sourire,encre,4.8))
  return g('Museau',{p:[f?168:147,182]},dessin,
    g('Truffe',{p:[0,-16],s:f?[83,80]:[108,110]},
      d('M-14 -4 C-13 -13 13 -13 14 -4 C16 3 6 11 0 11 C-6 11 -16 3 -14 -4Z',encre),
      e(-4,-5,5,2.5,'9D6576')))
}
export function tete(m) {
  return g('Tête',m.tete,oreille(m,false),oreille(m,true),
    m.f?joueFennec():jouesHerisson(),oeil(m,-1),oeil(m,1),bouche(m))
}
export function dos(m){return m.f?queue(m):piquants(m)}

export function pied({f,etat,cycle},side){
  const saute=['fete','niveau'].includes(etat)
  return g('Patte',{p:[160+side*28,268],r:saute?cycle([0,24,44,68,85,100],[0,0,-side*29,0,-side*12,0]):0,s:[side*100,100]},
    d('M-16 -5 L14 -9 Q15 5 22 9 C33 19 29 28 17 28 L-5 28 Q-19 28 -16 16Z',f?roux:brun,encre,4.4),
    d('M-13 18 Q2 4 20 10 C30 17 27 26 17 26 L-6 26 Q-14 26 -13 18Z',f?creme:caramel),
    l('M15 26 Q15 22 18 20',f?roux:brun,2.7))
}
export function corps({f,cycle,fort}){
  return g('Ventre',{},
    d('M122 196 Q90 256 115 272 C132 290 191 290 207 270 Q230 246 196 196Z',f?miel:caramel,encre,4.5),
    d('M126 265 Q117 250 140 218 L183 218 C232 292 147 289 126 265Z',creme),
    g('Pans du foulard',{a:[192,214],r:cycle([0,32,63,100],[0,10,-10*fort,0])},
      d('M188 215 Q212 207 232 234 Q210 241 188 222Z',f?vert:rose,encre,3.8),
      d('M186 211 Q210 194 241 208 Q226 225 191 219Z',f?lagon:corail,encre,3.8)),
    d('M111 204 Q153 219 205 201 L208 219 Q178 234 155 246 Q120 232 109 217Z',f?vert:rose,encre,4.3),
    d('M112 207 Q150 222 201 206 Q190 218 151 232 L155 237 Q136 231 112 216Z',f?lagon:'FF634F'),
    d('M123 217 Q140 222 165 220 Q144 228 123 217Z',f?eau:'FFA775'),
    d('M147 230 L155 222 L163 230 L155 239Z',or,encre,2.7),e(155,229,2,2,lait))
}
export function bras(m,side) {
  const {f,etat,cycle}=m
  const salut=etat==='salut'&&side===1, menton=etat==='reflechit'&&side===(f?1:-1)
  const coeur=etat==='triste', haut=['etonne','fete','niveau'].includes(etat)
  let r=cycle([0,31,66,100],[23,28,21,23])
  let coude=cycle([0,30,66,100],[-9,-14,-8,-9])
  if(salut){
    r=cycle([0,16,30,46,61,75,89,100],[107,116,109,118,108,116,106,107])
    coude=cycle([0,16,30,46,61,75,89,100],[28,62,18,60,18,62,26,28])
  } else if(haut||etat==='content'){
    const a=haut?(etat==='etonne'?87:112):57
    r=cycle([0,18,38,53,68,84,100],[a,a-24,a+11,a+5,a-15,a+14,a])
    coude=cycle([0,25,48,70,100],[24,4,26,12,24])
  } else if(menton||coeur){
    r=menton?-69:-56
    coude=menton?cycle([0,30,66,100],[-80,-89,-78,-80]):cycle([0,41,70,100],[-36,-25,-51,-36])
  } else if(etat==='parle'&&side===(f?1:-1)){
    r=cycle([0,22,44,63,82,100],[25,68,52,80,54,25])
    coude=cycle([0,25,50,80,100],[-5,26,2,32,-5])
  }
  const paume=salut||haut
  const long=salut?38:haut?28:20
  const poil=f?miel:caramel
  return g('Épaule',{p:[160+side*(coeur?42:40),menton?224:223],s:[-100*side,100]},
    g('Bras',{r},
      l('M0 0 L0 '+long,encre,28),
      l('M0 0 L0 '+long,poil,20),
      g('Poignet',{a:[0,20],p:[0,long],r:coude,s:paume?[116,119]:[100,100]},
        d('M-11 20 L-12 34 C-13 51 8 55 13 37 Q23 25 11 24 L10 20',f?creme:biscuit,encre,4.1),
        d('M-9 19 L8 19 L8 26 Q0 23 -9 29Z',poil),
        paume?[e(1,34,6,5,f?corail:brun),e(-5,41,2,2,rose),e(3,43,2,2,rose)]:l('M-3 46 L-3 42',f?caramel:brun,2.6))))
}

const etoile='M0 -16 Q3 -3 13 0 Q3 2 0 16 Q-3 3 -13 0 Q-3 -3 0 -16Z'
export function accents({etat,cycle,f}){
  const bijoux=[]
  function pulse(x,y,k,phase,c,forme=etoile) {
    const s=cycle([0,phase,phase+18,phase+36,100],[[0,0],[0,0],[k,k],[0,0],[0,0]])
    bijoux.push(g('Éclat',{p:[x,y],s,r:cycle([0,100],[-20,20])},d(forme,c)))
  }
  if(etat==='content'||etat==='fete'){
    pulse(32,112,124,9,'F99622'); pulse(288,80,120,23,lagon)
    pulse(293,200,92,44,'F99622');pulse(34,74,57,18,corail)
  }
  if(etat==='etonne'||etat==='salut'){
    const x=etat==='salut'?266:265
    bijoux.push(g('Sursaut',{p:[x,etat==='salut'?160:96],s:cycle([0,21,43,63,100],[[50,50],[100,100],[76,76],[105,105],[50,50]])},
      l('M0 0 L9 -17','F78A1A',7),l('M14 10 L32 1',rose,7)))
  }
  if(etat==='reflechit'){
    const x=f?144:68
    for(let i=0;i<3;i++) {
      const t=8+i*14
      bijoux.push(g('Idée',{p:[x+(f?1:-1)*i*20,(f?59:80)-17*i],s:cycle([0,t,t+15,83,100],[[12,12],[12,12],[100,100],[100,100],[12,12]])},
        e(0,0,5+i*2,5+i*2,[eau,lagon,or][i],marine,3.2)))
    }
  }
  if(etat==='triste'){
    bijoux.push(g('Cœur',{p:cycle([0,30,67,100],[[163,233],[163,233],[163,217],[163,233]]),
      s:cycle([0,30,52,66,75,92,100],[[0,0],[0,0],[121,121],[93,93],[105,105],[0,0],[0,0]])},
      d('M0 -7 C-11 -24 -34 -3 0 17 C34 -3 11 -24 0 -7Z','FF5863',encre,3.7),
      e(-8,-6,3,2.5,lait)))
  }
  if(['fete','niveau'].includes(etat)){
    for(let i=0;i<12;i++){
      const sens=i%2?1:-1, x=160+sens*(86+i*11%42), y=41+(i*49)%130
      const t=1+(i*13)%31
      const depart=[160+sens*88,210]
      bijoux.push(g('Papillote',{p:cycle([0,t,t+26,t+61,100],[depart,depart,[x+sens*12,y],[160+sens*142,y+70],[160+sens*142,y+70]]),
        o:cycle([0,t,t+10,t+42,t+61,100],[0,0,100,100,0,0]),r:cycle([0,100],[i*30,i*30+330])},
        l('M0 -5 L0 5',[lagon,corail,'FFB31A',iris][(i+Math.floor(i/4))%4],7)))
    }
  }
  if(etat==='niveau'){
    const v=[0,12,37,48,74,93,100]
    bijoux.push(g('Insigne',{p:cycle(v,[[160,91],[160,91],[160,56],[160,67],[160,60],[160,52],[160,91]]),
      s:cycle(v,[0,0,118,92,100,0,0].map(k=>[k,k])),r:cycle(v,[-30,-30,10,-8,0,20,-30])},
      e(0,0,39,39,'EC7827',encre,4.6),e(0,-3,36,35,or),
      e(0,-3,29,28,miel,'FFF2A5',3),
      d('M0 -28 L8 -11 L27 -8 L13 5 L17 23 L0 14 L-17 23 L-13 5 L-27 -8 L-8 -11Z',lait,'CC571D',3.3)))
    for(const x of [98,222]){
      pulse(x,74,94,29,lagon);pulse(x,38,62,54,'FF931E')
    }
  }
  return bijoux
}

