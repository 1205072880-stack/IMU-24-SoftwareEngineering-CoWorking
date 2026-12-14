const {chromium,request}=require('../.local/browser-tests/node_modules/playwright')
const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict')
const root=path.resolve(__dirname,'..'),demo=JSON.parse(fs.readFileSync(path.join(root,'.local/defense-demo.json'),'utf8'))
const out=path.join(root,'.local/staff-actions');fs.mkdirSync(out,{recursive:true})
const stamp=Date.now().toString().slice(-7),checks=[]
const pass=test=>{checks.push(test);console.log('PASS '+test)}
async function data(r){assert.equal(r.status(),200);const body=await r.json();assert.equal(body.code,1,body.msg);return body.data}
async function until(check){for(let i=0;i<100;i++){if(await check())return;await new Promise(r=>setTimeout(r,200))}throw Error('状态未更新')}
async function main(){
 const browser=await chromium.launch({channel:'msedge',headless:true})
 const clients=[],cleanup=[];let currentPage
 try{
  for(const role of ['admin','merchant']){
   const account=demo.accounts.find(a=>a.role===role),port=role==='admin'?3000:3001
   const context=await browser.newContext({viewport:{width:1440,height:1050}}),page=await context.newPage();currentPage=page
   await page.goto(`http://127.0.0.1:${port}/login`)
   await page.getByPlaceholder('请输入账号').fill(account.username);await page.getByPlaceholder('请输入密码').fill(account.password)
   await page.getByRole('button',{name:'登 录',exact:true}).click();await page.waitForURL('**/dashboard')
   const menus=(await page.locator('.el-menu-item').allTextContents()).map(x=>x.trim())
   assert.deepEqual(menus,role==='admin'?['工作台','用户与钱包','订单查询','食堂管理','商家管理','论坛管理','优惠券管理']:['工作台','订单管理','菜品管理','销量与备餐','分类管理','店铺设置','营销管理'])
   await page.screenshot({path:path.join(out,role+'-workbench.png'),fullPage:true})
   const api=await request.newContext({baseURL:'http://127.0.0.1:8080'});clients.push(api)
   await data(await api.post('/employee/login',{data:account}))
   if(role==='admin'){
    await page.goto(`http://127.0.0.1:${port}/canteen`)
    await page.getByRole('button',{name:'新建食堂',exact:true}).click()
    const dialog=page.getByRole('dialog',{name:'新建食堂',exact:true})
    const name='验收食堂'+stamp
    cleanup.push(async()=>{const result=await data(await api.get('/canteen/page?page=1&pageSize=100&name='+encodeURIComponent(name)));for(const row of result.records.filter(r=>r.name===name))if(row.status===1)await data(await api.post('/canteen/status/0?ids='+row.id))})
    await dialog.getByPlaceholder('请输入食堂名称').fill(name)
    await dialog.getByPlaceholder('请输入食堂位置').fill('独立页面验收场景')
    await dialog.getByRole('button',{name:'确定',exact:true}).click();await dialog.waitFor({state:'hidden'})
    await page.getByPlaceholder('搜索食堂名称').fill(name);await page.getByRole('button',{name:'查询',exact:true}).click()
    const row=page.locator('.el-table__row').filter({hasText:name});await row.waitFor()
    await row.getByRole('button',{name:'编辑',exact:true}).click()
    const edit=page.getByRole('dialog',{name:'编辑食堂',exact:true})
    await edit.getByPlaceholder('请输入食堂位置').fill('页面验收已完成')
    await edit.getByRole('button',{name:'确定',exact:true}).click();await edit.waitFor({state:'hidden'})
    await until(async()=>(await row.innerText()).includes('页面验收已完成'))
    await row.locator('.el-switch').click()
    await until(async()=>{const r=await data(await api.get('/canteen/page?page=1&pageSize=100&name='+encodeURIComponent(name)));return r.records[0]?.status===0})
    assert.equal(await page.getByRole('button',{name:'删除',exact:true}).count(),0)
    pass('管理员真实角色菜单正确，独立食堂新增/编辑/停业操作通过')
    const stopped=(await data(await api.get('/canteen/page?page=1&pageSize=100&name='+encodeURIComponent(name)))).records.find(c=>c.name===name)
    const shopName='闭店窗口'+stamp
    await data(await api.post('/merchant',{data:{name:shopName,canteenId:stopped.id,status:1}}))
    const shop=(await data(await api.get('/merchant/page?page=1&pageSize=100&name='+encodeURIComponent(shopName)))).records.find(s=>s.name===shopName)
    const catName='闭店分类'+stamp
    await data(await api.post('/category',{data:{name:catName,type:1,sort:999,merchantId:shop.id}}))
    const cat=(await data(await api.get('/category/list?type=1'))).find(c=>c.name===catName)
    const foodName='闭店餐品'+stamp
    await data(await api.post('/dish',{data:{name:foodName,categoryId:cat.id,merchantId:shop.id,canteenId:stopped.id,price:1000,image:'',status:1,flavors:[]}}))
    const food=(await data(await api.get('/dish/page?page=1&pagesize=100&name='+encodeURIComponent(foodName)))).records.find(d=>d.name===foodName)
    const studentAccount=await data(await api.post('/userAuth/register',{data:{studentNo:'07'+Date.now().toString().slice(-8),phone:'192'+Date.now().toString().slice(-8),password:'Closed-canteen-'+stamp}}))
    const student=await request.newContext({baseURL:'http://127.0.0.1:8080',extraHTTPHeaders:{Authorization:'Bearer '+studentAccount.token}});clients.push(student)
    assert.equal((await data(await student.get('/merchant/list?canteenId='+stopped.id))).length,0)
    assert.equal((await (await student.post('/shoppingCart/add',{data:{dishId:food.id}})).json()).code,0)
    try{
     await data(await api.post('/canteen/status/1?ids='+stopped.id))
     await data(await student.post('/shoppingCart/add',{data:{dishId:food.id}}))
     await data(await api.post('/canteen/status/0?ids='+stopped.id))
     assert.equal((await (await student.post('/order/submit',{data:{deliveryType:1}})).json()).code,0)
    }finally{await data(await api.post('/canteen/status/0?ids='+stopped.id));await data(await api.put('/merchant',{data:{id:shop.id,status:0}}))}
    pass('停业食堂的窗口不展示，禁止加购与旧购物车继续下单')
   }else{
    await page.goto(`http://127.0.0.1:${port}/category`)
    await page.getByRole('button',{name:'新建分类',exact:true}).click()
    const name='验收分类'+stamp,dialog=page.getByRole('dialog',{name:'新建分类',exact:true})
    await dialog.getByPlaceholder('请输入分类名称').fill(name)
    await dialog.getByRole('button',{name:'确定',exact:true}).click();await dialog.waitFor({state:'hidden'})
    const categories=await data(await api.get('/category/list?type=1')),category=categories.find(c=>c.name===name)
    assert(category);assert(categories.every(c=>!c.merchantId||c.merchantId===demo.shops[0].id))
    const page2=await data(await api.get('/category/page?page=1&pagesize=100&type=2'));assert(page2.records.every(c=>c.type===2))
    pass('分类新建生效，类型筛选与商家分类隔离正确')
    // 新建含口味的独立菜品，随后用页面改价，检查原口味未丢失。
    const dishName='验收口味餐品'+stamp
    await data(await api.post('/dish',{data:{name:dishName,categoryId:category.id,price:1234,image:'',description:'页面验收专用',status:0,flavors:[{name:'口味',value:'["正常","少辣"]'}]}}))
    await page.goto(`http://127.0.0.1:${port}/food`)
    await page.getByPlaceholder('搜索菜品名称').fill(dishName);await page.getByRole('button',{name:'查询',exact:true}).click()
    const row=page.locator('.el-table__row').filter({hasText:dishName});await row.waitFor()
    await row.getByRole('button',{name:'编辑',exact:true}).click()
    const edit=page.getByRole('dialog',{name:'编辑菜品',exact:true})
    await edit.getByPlaceholder('请输入价格').fill('13.34')
    await edit.getByRole('button',{name:'确定',exact:true}).click();await edit.waitFor({state:'hidden'})
    const listed=await data(await api.get('/dish/page?page=1&pagesize=100&categoryId='+category.id))
    assert(listed.records.every(d=>d.categoryId===category.id))
    const dish=listed.records.find(d=>d.name===dishName),detail=await data(await api.get('/dish/'+dish.id))
    assert.equal(Number(detail.price),1334);assert.equal(detail.flavors.length,1);assert.equal(detail.flavors[0].value,'["正常","少辣"]')
    await row.locator('.el-switch').click();await until(async()=>(await data(await api.get('/dish/'+dish.id))).status===1)
    await row.locator('.el-switch').click();await until(async()=>(await data(await api.get('/dish/'+dish.id))).status===0)
    pass('菜品页面编辑不丢口味，元分换算、分类筛选、上下架正确')
    await page.getByRole('button',{name:'新建菜品',exact:true}).click()
    const create=page.getByRole('dialog',{name:'新建菜品',exact:true})
    const newName='验收新餐品'+stamp
    await create.getByPlaceholder('请输入菜品名称').fill(newName)
    await create.getByText('请选择菜品分类',{exact:true}).click();await page.getByRole('option',{name,exact:true}).click()
    await create.getByPlaceholder('请输入价格').fill('9.90')
    await create.getByRole('button',{name:'确定',exact:true}).click();await create.waitFor({state:'hidden'})
    const created=(await data(await api.get('/dish/page?page=1&pagesize=100&categoryId='+category.id))).records.find(d=>d.name===newName)
    assert(created);assert.equal(Number(created.price),990)
    await page.getByPlaceholder('搜索菜品名称').fill(newName);await page.getByRole('button',{name:'查询',exact:true}).click()
    await page.locator('.el-table__row').filter({hasText:newName}).getByRole('button',{name:'编辑',exact:true}).click()
    const imageDialog=page.getByRole('dialog',{name:'编辑菜品',exact:true})
    const images=path.join(root,'backend/src/main/resources/food_img')
    const image=fs.readdirSync(images).find(f=>f.endsWith('.jpg'))
    const upload=page.waitForResponse(r=>r.url().includes('/api/common/upload') && r.request().method()==='POST')
    await imageDialog.locator('input[type=file]').setInputFiles(path.join(images,image))
    const imageName=await data(await upload)
    await imageDialog.getByRole('button',{name:'确定',exact:true}).click();await imageDialog.waitFor({state:'hidden'})
    assert.equal((await data(await api.get('/dish/'+created.id))).image,imageName)
    assert.equal((await api.get('/common/download?name='+encodeURIComponent(imageName))).status(),200)
    pass('商家网页图片上传、保存菜品图片和真实图片下载通过')
    await data(await api.post('/dish/status/0?ids='+created.id,{data:{}}))
    pass('新建菜品可不上传图片，保存真实价格；验收餐品已停售')
    await page.goto(`http://127.0.0.1:${port}/settings`)
    const before=await data(await api.get('/merchantSettings'))
    try{
     await page.locator('.el-switch').click()
     await until(async()=>(await data(await api.get('/merchantSettings'))).autoAcceptOrder!==before.autoAcceptOrder)
     await page.reload();await page.locator('.el-switch').waitFor()
     assert.equal(await page.getByRole('switch').getAttribute('aria-checked'),String(before.autoAcceptOrder!==1))
    }finally{
     const now=await data(await api.get('/merchantSettings'))
     if(now.autoAcceptOrder!==before.autoAcceptOrder)await data(await api.put('/merchantSettings/toggleAutoAccept'))
    }
    pass('自动接单设置保存并可刷新恢复，测试后恢复原设置')
    await context.clearCookies();await page.getByRole('button',{name:'刷新设置',exact:true}).click()
    await page.waitForURL('**/login?redirect=*')
    pass('商家会话过期自动返回登录页')
   }
   await context.close()
  }
  fs.writeFileSync(path.join(out,'report.json'),JSON.stringify({verifiedAt:new Date().toISOString(),checks},null,2))
 }catch(e){await currentPage?.screenshot({path:path.join(out,'failure.png'),fullPage:true}).catch(()=>{});throw e}
 finally{await browser.close();for(const task of cleanup)await task();for(const client of clients)await client.dispose()}
}
main().catch(e=>{console.error(e.message);process.exitCode=1})
