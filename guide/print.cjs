const {chromium} = require('playwright');
const fs = require('node:fs');
const {pathToFileURL} = require('node:url');
const path = require('node:path');
(async()=>{
 fs.mkdirSync('artifacts',{recursive:true});
 const browser=await chromium.launch({channel:process.env.CHROME_CHANNEL || 'chrome',headless:true});
 try {
 const tab=await browser.newPage({viewport:{width:720,height:1020}});
 await tab.goto(pathToFileURL(path.resolve('guide/guide.html')).href);
 await tab.emulateMedia({media:'print'});
 await tab.evaluate(()=>document.fonts.ready);
 const report=await tab.evaluate(()=>Array.from(document.querySelectorAll('section')).map(s=>{
 const footer=s.querySelector('footer').getBoundingClientRect();
 const main=s.querySelector('main').getBoundingClientRect();
 return {free:Math.round(footer.top-main.bottom),width:s.scrollWidth,overflow:s.scrollHeight-s.clientHeight};
 }));
 console.log(report);
 if(!await tab.evaluate(()=>Array.from(document.images).every(i=>i.complete&&i.naturalHeight>0)
    && [...document.fonts].every(font=>font.status==='loaded')))throw Error('Missing asset');
 await tab.pdf({path:'artifacts/Varizban-Guide-FA.pdf',printBackground:true,preferCSSPageSize:true,tagged:true,outline:true});
 if(report.some(p=>p.free<0||p.overflow>1))process.exitCode=2;
 }finally{await browser.close();}
})().catch(err=>{console.error(err);process.exitCode=1;});
