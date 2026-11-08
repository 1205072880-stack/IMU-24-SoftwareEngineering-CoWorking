const {chromium}=require('../.local/browser-tests/node_modules/playwright')
const fs=require('node:fs'),path=require('node:path')
const root=path.resolve(__dirname,'..'), demo=JSON.parse(fs.readFileSync(path.join(root,'.local/defense-demo.json'),'utf8'))
const routes={admin:['dashboard','user','order','food','category','merchant','merchant-application','canteen','announcement','statistics','system','member'],merchant:['dashboard','order','food','category','announcement','settings','system','review','message']}
async function main(){
 const browser=await chromium.launch({channel:'msedge',headless:true}), report=[]
 try{for(const role of ['admin','merchant']){
  const context=await browser.newContext(),page=await context.newPage(),account=demo.accounts.find(a=>a.role===role),port=role==='admin'?3000:3001
  await page.goto(`http://127.0.0.1:${port}/login`)
  await page.getByPlaceholder('请输入账号').fill(account.username);await page.getByPlaceholder('请输入密码').fill(account.password)
  await page.getByRole('button',{name:'登 录',exact:true}).click();await page.waitForURL(url=>!url.pathname.includes('login'))
  for(const route of routes[role]){
   const failures=[],errors=[],requests=[]
   const response=async r=>{if(!r.url().includes('/api/'))return;requests.push(new URL(r.url()).pathname);try{const json=await r.json();if(r.status()>=400||json.code===0)failures.push({path:new URL(r.url()).pathname,status:r.status(),message:json.msg})}catch{if(r.status()>=400)failures.push({path:new URL(r.url()).pathname,status:r.status()})}}
   const error=e=>errors.push(e.message)
   page.on('response',response);page.on('pageerror',error)
   await page.goto(`http://127.0.0.1:${port}/${route}`);await page.waitForTimeout(800)
   report.push({role,route,landed:new URL(page.url()).pathname,requests:[...new Set(requests)],failures,errors,menus:await page.locator('.el-menu-item').allTextContents()})
   page.off('response',response);page.off('pageerror',error)
   console.log(role+'/'+route,JSON.stringify({landed:new URL(page.url()).pathname,failures,errors}))
  }await context.close()
 }}finally{await browser.close();fs.writeFileSync(path.join(root,'.local/staff-pages-'+(process.env.AUDIT_STAGE||'before')+'.json'),JSON.stringify(report,null,2))}
}main().catch(e=>{console.error(e.message);process.exitCode=1})
