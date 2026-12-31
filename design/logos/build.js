// Draws the logo options (108x108, adaptive-icon grid) and a preview sheet: node build.js
const fs=require('fs'),{chromium}=require('playwright');
const G='#3DDC84',INK='#17352A',W='#FFFFFF',R='#EA4335',B='#4285F4',Y='#FBBC04';
const ant=(cx,cy,r,c,w)=>[-1,1].map(s=>`<path d="M${cx+s*r*.5},${cy-r*.8} L${cx+s*r*.76},${cy-r*1.25}" stroke="${c}" stroke-width="${w}" stroke-linecap="round" fill="none"/>`).join('');
const eyes=(cx,cy,r,c)=>[-1,1].map(s=>`<circle cx="${cx+s*r*.43}" cy="${cy-r*.42}" r="${r*.115}" fill="${c}"/>`).join('');
const head=(cx,cy,r,c,e)=>ant(cx,cy,r,c,r*.13)+`<path d="M${cx-r},${cy} a${r},${r} 0 0 1 ${2*r},0 z" fill="${c}" stroke="${c}" stroke-width="1.5" stroke-linejoin="round"/>`+eyes(cx,cy,r,e);
const rr=(x,y,w,h,r,c)=>`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${c}"/>`;
const L=[
['1-choi','Cầm chổi',INK, head(47,46,14,G,INK)+`<path d="M32.3,49 h29.4 v17 a4,4 0 0 1 -4,4 h-21.4 a4,4 0 0 1 -4,-4 z" fill="${G}"/>`
 +rr(25,49,5.4,16,2.7,G)+rr(38,66,5.6,13,2.8,G)+rr(50.4,66,5.6,13,2.8,G)
 +`<g transform="rotate(10 72 56)">${rr(70.6,32,2.8,32,1.4,W)}<path d="M68,61 h8 l4,15 h-16 z" fill="${Y}" stroke="${Y}" stroke-width="1.5" stroke-linejoin="round"/>${rr(66.5,60,11,3.4,1.2,R)}</g>`
 +`<path d="M62.5,51.7 L70.5,55" stroke="${G}" stroke-width="5.4" stroke-linecap="round"/>`],
['2-thung-rac','Thùng rác',W, `<g transform="rotate(11 73 50)">${head(54,49.5,19,G,W)}</g>`
 +`<path d="M35,53 h38 l-2.6,22.4 a4,4 0 0 1 -4,3.6 h-24.8 a4,4 0 0 1 -4,-3.6 z" fill="${G}"/>`
 +[46,54,62].map(x=>rr(x-1.4,59,2.8,14,1.4,W)).join('')],
['3-o-ung-dung','Thân là ô ứng dụng',W, head(54,50.5,20.2,G,W)+rr(33.2,54,12.4,12.4,3.4,B)+rr(47.8,54,12.4,12.4,3.4,Y)+rr(62.4,54,12.4,12.4,3.4,B)+rr(33.2,68.6,12.4,12.4,3.4,Y)+rr(47.8,68.6,12.4,12.4,3.4,B)+rr(62.4,72.3,12.4,5,2.5,R)],
['4-khuon-mat','Khuôn mặt dấu trừ',G, ant(54,55,25,W,3.4)+`<path d="M29,55 a25,25 0 0 1 50,0 v9 a9,9 0 0 1 -9,9 h-32 a9,9 0 0 1 -9,-9 z" fill="${W}"/><circle cx="43.5" cy="48" r="3.4" fill="${INK}"/><circle cx="64.5" cy="48" r="3.4" fill="${INK}"/>`+rr(43,59,22,6,3,R)],
['5-terminal','Terminal ADB','#D7F8E5', head(54,48,20,'#0B8F4D','#D7F8E5')+rr(33.2,51.5,41.6,26,5,INK)
 +`<path d="M41,59 l6,5.5 l-6,5.5" fill="none" stroke="${G}" stroke-width="3.4" stroke-linecap="round" stroke-linejoin="round"/>`+rr(52,68.3,13,3.4,1.7,W)],
['6-xoay-vong','Xoá & khôi phục',INK, head(52.5,61.5,13.5,G,INK)
 +`<path d="M77.4,40.5 A27,27 0 1 0 81,54" fill="none" stroke="${W}" stroke-width="4.6" stroke-linecap="round"/><path d="M80.5,31.5 v12.5 h-12.5 z" fill="${W}" stroke="${W}" stroke-width="2" stroke-linejoin="round"/>`],
];
// Scale and centre [scale, centre x, centre y] so every logo stays inside the round mask
const fit=[[.94,53.5,54],[.88,54.5,50],[.88,54,54],[.86,54,49.5],[.9,54,51.5],[.88,54,54]];
L.forEach((l,i)=>{const[k,x,y]=fit[i];l[3]=`<g transform="translate(54 54) scale(${k}) translate(${-x} ${-y})">${l[3]}</g>`});
const svg=(l,a='')=>`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" ${a}><rect width="108" height="108" fill="${l[2]}"/>${l[3]}</svg>`;
const crop=(l,s,rad)=>`<div style="width:${s}px;height:${s}px;border-radius:${rad};overflow:hidden;box-shadow:0 1px 5px #0003">${svg(l).replace('0 0 108 108','18 18 72 72')}</div>`;
(async()=>{
 for(const l of L)fs.writeFileSync(l[0]+'.svg',svg(l)+'\n');
 const b=await chromium.launch(),p=await b.newPage({viewport:{width:960,height:800},deviceScaleFactor:2});
 await p.setContent(`<style>body{margin:0;background:#E9ECEF;font:600 19px sans-serif;color:#222;display:grid;grid-template-columns:repeat(3,1fr);height:800px}section{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:18px}.r{display:flex;gap:18px;align-items:center}svg{display:block}</style>`
 +L.map((l,i)=>`<section>${crop(l,190,'28%')}<div class="r">${crop(l,64,'50%')}${crop(l,48,'28%')}${crop(l,28,'50%')}</div>${i+1}. ${l[1].replace('&','&amp;')}</section>`).join(''));
 await p.screenshot({path:'preview.png'});await b.close();
})();
