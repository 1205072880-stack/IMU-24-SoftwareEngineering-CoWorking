# 校园订餐系统

校园订餐系统提供学生、管理员和商家三个 Web 入口。学生在线点餐并用本地钱包付款，商家出餐后由学生到窗口自取。系统还提供平台券、商家券和食堂论坛。钱包余额用于课程演示，三端都可在浏览器使用。

| 页面 | 本机地址 | 源码 |
| --- | --- | --- |
| 学生端 | http://127.0.0.1:3002 | `frontend/student` |
| 商家端 | http://127.0.0.1:3001 | `frontend/merchant` |
| 管理端 | http://127.0.0.1:3000 | `frontend/admin` |

## 系统功能与使用流程

三端使用同一个后端和数据库。首次体验请先按下文启动系统并生成演示账号。管理员和商家同时登录时，请分别使用不同浏览器，或分别使用普通窗口和无痕窗口，避免员工登录会话互相覆盖。

### 学生端

学生可以按食堂和窗口浏览、搜索餐品，管理购物车，领取平台券和商家券，查看订单进度与钱包流水。右下角的「食堂论坛」支持发帖、评论、收藏和举报。

1. 用手机号注册或登录。新账号初始余额为 0，演示时可以使用已有余额的学生演示账号，或请管理员调整余额。
2. 进入「选餐」，选择食堂和窗口，将餐品加入购物车。一次订单对应一个窗口。
3. 如需使用优惠券，从「领券中心」或「本窗口优惠」领取，在「我的卡包」查看有效期。购物车会推荐最省的可用组合，也可以换券或不用券。
4. 点击「提交订单」，在「我的订单」核对实付金额并点击「钱包支付」。订单变为「待取餐」后，到对应窗口出示完整订单号。
5. 商家确认交餐后，订单显示「已完成」。可以在「我的钱包」查看扣款和退款流水。

### 管理员端（Admin）

管理员可以维护食堂信息与营业状态，查询学生及其钱包流水，核对全平台订单，管理平台优惠券、监管商家活动，以及处理论坛举报。

1. 用管理员账号登录，从「食堂管理」维护食堂信息，按需设置营业状态。
2. 在「用户与钱包」按学生手机号查找账号，打开「钱包管理」，填写**调整后的余额**和原因，确认后查看流水。
3. 在「优惠券管理」创建并发布平台券，配置门槛、库存和适用范围，也可以发给指定学生。这里还能查看领取与核销统计，暂停、下架或作废违规的商家活动。
4. 用「订单查询」按订单号核对金额和进度。「论坛管理」可处理举报、删除内容、置顶帖子或管理禁言。

### 商家端

商家可以维护本店菜品、分类及上下架状态，设置自动接单，处理本店订单和退款，也可以在论坛发布商家动态。

1. 用对应窗口的商家账号登录，在「分类管理」和「菜品管理」维护分类、菜品、价格与上架状态。在「店铺设置」按需开启自动接单。
2. 在「订单管理」找到已付款的「待接单」订单，点击「接单」。开启自动接单的订单付款后直接进入「制作中」。
3. 制作完成后点击「出餐完成」，学生会看到「待取餐」。到窗口交餐时核对完整订单号，再点「确认已取餐」。
4. 需要退款时，待接单订单可以「拒单」并退回实付款。支持部分退款的新订单可在详情按餐品数量退回对应实付金额。
5. 在「营销管理」创建、发布、暂停或恢复本店优惠券，并查看领取、核销记录和活动统计。

### 三端协作示例

在「答辩演示食堂」的「答辩·家常饭窗口」演示一笔用券订单。管理员先确认学生钱包有余额，商家创建并发布本店「满 ¥30 减 ¥5」券。学生领券后，将两份 ¥16 的宫保鸡丁饭加入购物车，仅选中这张券，确认实付 ¥27 后下单并用钱包付款。商家接单、出餐、核对订单号后确认取餐。学生可以查看订单和扣款，商家与管理员可以查看对应的核销记录。

## Windows 本机运行

前端使用 Vue 3 和 Vite，后端使用 Java 8、Spring Boot 2.4 和 Maven，数据库使用 MySQL 8。以下命令在 Windows PowerShell 中运行，下载代码后的步骤均在项目根目录执行。

### 1. 安装环境并下载代码

安装 Git、JDK 8、Maven 3.6+、MySQL 8、Python 3 和 Node.js 22.12+（或兼容 Vite 8 的更新版本）。确保 `git`、`mvn.cmd`、`mysql.exe`、`python`、`node` 和 `npm.cmd` 在 PATH 中，`JAVA_HOME` 指向 **JDK 8 安装目录**，而不是 `bin` 目录。

```powershell
git clone https://github.com/1205072880-stack/IMU-24-SoftwareEngineering-CoWorking.git
cd IMU-24-SoftwareEngineering-CoWorking
java -version
mvn.cmd -version
mysql.exe --version
python --version
node --version
npm.cmd --version
```

后端构建时如果 `mvn.cmd -version` 显示的 Java 版本不是 8，请先修正 `JAVA_HOME`，并重新打开 PowerShell。启动脚本也会从 `$env:JAVA_HOME\bin\java.exe` 运行后端。

### 2. 配置本机参数并初始化独立数据库

先启动本机 MySQL 服务。在项目根目录运行下面的 PowerShell 命令，输入本机 MySQL root 密码。配置只保存在被 Git 忽略的 `.local/runtime.json` 中；不要上传或转发它。数据库名形如 `campus_repair_20261108`，与已有的 `reggie` 库分开。

```powershell
New-Item -ItemType Directory -Force .local | Out-Null
$dbPassword = Read-Host '请输入本机 MySQL root 密码'
$config = @{
  database = ('campus_repair_' + (Get-Date -Format 'yyyyMMdd'))
  username = 'root'
  password = $dbPassword
  jwtSecret = ([guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N'))
  mysqlExecutable = (Get-Command mysql.exe).Source
} | ConvertTo-Json
[System.IO.File]::WriteAllText(
  (Join-Path (Resolve-Path .local).Path 'runtime.json'),
  $config,
  (New-Object System.Text.UTF8Encoding($false))
)
Remove-Variable dbPassword, config
python scripts/prepare-local-db.py
```

数据库脚本会把 `backend/sql/reggie.sql` 导入到**尚不存在的独立测试库**，再依次应用 V2 钱包、V3 论坛和 V4 优惠券迁移。重复执行时会检查迁移标记，不会重建已有测试库。如果提示目标库已经存在却没有标记，请先核对库名，不要直接清库或重新导入。脚本连接本机 `127.0.0.1:3306`；三个前端通过 Vite 代理访问本机 `8080` 后端。

### 3. 安装依赖并构建

```powershell
npm.cmd --prefix frontend/student ci
npm.cmd --prefix frontend/merchant ci
npm.cmd --prefix frontend/admin ci
mvn.cmd -f backend/pom.xml clean verify
```

第一次安装需要网络下载依赖。`verify` 会运行后端测试并生成 `backend/target/reggie-1.0-SNAPSHOT.jar`。三个前端启动时由 Vite 提供开发页面；如需检查生产构建，可分别运行 `npm.cmd --prefix frontend/student run build`、`npm.cmd --prefix frontend/merchant run build`、`npm.cmd --prefix frontend/admin run build`。

### 4. 启动并生成本机演示账号

```powershell
.\start-local.bat
python scripts/prepare-defense-demo.py
```

先等待启动脚本提示三个 Web 页面和后端已经就绪，再运行第二条命令。演示脚本只向当前独立测试库追加一组食堂、窗口、餐品和账号，并通过管理员接口初始化演示钱包余额；重复运行会复用本机清单。管理员、商家、学生的随机账号和密码保存在 **`.local/答辩演示账号.md`**，不会上传 GitHub。请按上表地址在本机浏览器打开并登录，也可以在学生端自行注册手机号和密码。新注册学生的初始钱包余额为 0，可由演示管理员在用户管理页调整。

停止本项目启动的进程：

```powershell
.\stop-local.bat
```

启动脚本检查端口 `8080`、`3000`、`3001`、`3002`，不会停止其他程序。如果提示端口占用，先确认是否已启动本项目；启动失败时查看 `.local/logs/`。后端代码更新后，先运行 `stop-local.bat`，重新执行 `mvn.cmd -f backend/pom.xml clean verify`，再启动。前端依赖更新后重新执行对应目录的 `npm.cmd --prefix ... ci`。

这些 `127.0.0.1` 地址仅供运行项目的**那台电脑**访问。把代码上传 GitHub 只是共享源码，不会自动部署网站或共享本机数据库。

### 已有本机环境如何升级

已在本地 `main` 分支的队友，可在项目根目录停止服务、拉取新版、迁移现有独立数据库，再重建和启动。

```powershell
.\stop-local.bat
git pull --ff-only origin main
python scripts/prepare-local-db.py
mvn.cmd -f backend/pom.xml clean verify
.\start-local.bat
```

继续使用现有的 `.local/runtime.json`。V3 增加论坛表，V4 增加优惠券表，重复执行会检查迁移记录。Docker 数据卷的升级方法见下方模块文档。

## 开发资料

- [学生端功能与操作](docs/student-web.md)
- [食堂论坛与升级说明](docs/canteen-forum.md)
- [优惠券规则与升级说明](docs/coupons.md)
- [学生端视觉实现](docs/student-glass/README.md)
- [管理端与商家端页面验收](docs/staff-page-audit.md)
- [答辩演示指南](答辩演示指南.md)

仓库中的 `backend/sql/reggie.sql` 是历史演示数据快照，包含示例账号、手机号和地址；公开仓库不适合存放真实个人信息或真实密码。请勿把 `.local/`、环境变量文件、令牌、数据库备份和用户真实数据提交到 Git。
