# 校园订餐系统

本项目的课程演示入口是 **Web 网页、到窗口自取**。学生可以注册、选餐、下单并使用本地钱包支付；商家处理接单、出餐和取餐；管理员管理用户、钱包、食堂与订单。三端登录后可访问食堂论坛。钱包是课程演示余额，不接入真实支付。`frontend/user` 是保留的历史小程序代码，本机运行当前系统不需要微信开发者工具。

| 页面 | 本机地址 | 源码 |
| --- | --- | --- |
| 学生端 | http://127.0.0.1:3002 | `frontend/student` |
| 商家端 | http://127.0.0.1:3001 | `frontend/merchant` |
| 管理端 | http://127.0.0.1:3000 | `frontend/admin` |

前端使用 Vue 3 和 Vite；后端使用 Java 8、Spring Boot 2.4 和 Maven；数据库使用 MySQL 8。以下步骤适用于 **Windows PowerShell**，所有命令都在项目根目录执行。

## 1. 安装环境并下载代码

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

## 2. 配置本机参数并初始化独立数据库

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

## 3. 安装依赖并构建

```powershell
npm.cmd --prefix frontend/student ci
npm.cmd --prefix frontend/merchant ci
npm.cmd --prefix frontend/admin ci
mvn.cmd -f backend/pom.xml clean verify
```

第一次安装需要网络下载依赖。`verify` 会运行后端测试并生成 `backend/target/reggie-1.0-SNAPSHOT.jar`。三个前端启动时由 Vite 提供开发页面；如需检查生产构建，可分别运行 `npm.cmd --prefix frontend/student run build`、`npm.cmd --prefix frontend/merchant run build`、`npm.cmd --prefix frontend/admin run build`。

## 4. 启动并生成本机演示账号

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

## 食堂论坛

三端登录后，点页面右下角的「食堂论坛」即可打开。学生和商家可以发帖并添加最多 3 张 JPG 或 PNG 图片，按分类和热度查看帖子，点赞、收藏、评论、回复和举报。管理员从侧栏的「论坛管理」处理举报、置顶、精华、删除和禁言。

如果你之前已经运行过系统，拉取新代码后，在项目根目录执行以下命令为现有独立数据库补上论坛表，然后打开网页。

```powershell
.\stop-local.bat
python scripts/prepare-local-db.py
mvn.cmd -f backend/pom.xml clean verify
.\start-local.bat
```

复用现有 `.local/runtime.json`。V3 增加论坛表，V4 增加优惠券表，重复执行会检查迁移记录。已有 Docker 数据卷的升级方式见[论坛开发与验收说明](docs/canteen-forum.md)。

## 优惠券

学生端从「领券中心」领取优惠券，在「我的卡包」查看状态，购物车会试算推荐组合。商家端从「营销管理」创建本店活动，管理端从「优惠券管理」发布平台券、定向发放并处理商家违规活动。已有本机数据库通过 `python scripts/prepare-local-db.py` 补上 V4，再按上文构建与启动后端。详细规则见[优惠券功能与升级说明](docs/coupons.md)。

## 开发资料

- [学生端功能与操作](docs/student-web.md)
- [学生端视觉实现](docs/student-glass/README.md)
- [管理端与商家端页面验收](docs/staff-page-audit.md)
- [答辩演示指南](答辩演示指南.md)

仓库中的 `backend/sql/reggie.sql` 是历史演示数据快照，包含示例账号、手机号和地址；公开仓库不适合存放真实个人信息或真实密码。请勿把 `.local/`、环境变量文件、令牌、数据库备份和用户真实数据提交到 Git。
