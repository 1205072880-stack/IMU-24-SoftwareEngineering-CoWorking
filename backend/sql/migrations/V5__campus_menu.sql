-- 旧账号保留手机号登录，登录后可补绑学号。旧帖子保留。
ALTER TABLE user ADD COLUMN student_no CHAR(10) NULL, ADD UNIQUE KEY uk_student_no(student_no);
ALTER TABLE forum_post ADD COLUMN merchant_id BIGINT NULL, ADD COLUMN order_id BIGINT NULL,
 ADD INDEX ix_forum_merchant(merchant_id), ADD INDEX ix_forum_order(order_id);

START TRANSACTION;
-- 仅匹配原始样例，保留已替换的图片和历史订单快照。
CREATE TEMPORARY TABLE campus_seed (id BIGINT PRIMARY KEY, old_name VARCHAR(64), old_image VARCHAR(200), old_price INT,
  photo VARCHAR(32), price INT, intro VARCHAR(100), flavor VARCHAR(10)) DEFAULT CHARSET=utf8mb4;
INSERT INTO campus_seed VALUES
(1397849739276890114,'辣子鸡','014d3a61-754a-42ce-91e6-ccd318cc029b.jpg',7800,'campus-01.jpg',1300,'干辣椒与鸡块炒制','辣度'),
(1397850140982161409,'毛氏红烧肉','0ca25a1c-fff2-4a51-81e1-b985ac28f5ec.jpg',6800,'campus-02.jpg',1500,'小份红烧五花肉','辣度'),
(1397850392090947585,'组庵鱼翅','267ce60f-6a2b-4a43-ba29-ac635aa98071.jpg',4800,'campus-03.jpg',2200,'小盅金汤羹',''),
(1397850851245600769,'霸王别姬','847efe88-16ed-4e5d-a03c-506ea6013dff.jpg',12800,'campus-04.jpg',2400,'鸡肉甲鱼炖盅',''),
(1397851099502260226,'全家福','880eaab0-46a6-426d-9c0b-b7d0a40ed488.jpg',11800,'campus-05.jpg',1600,'丸子与蔬菜什锦煲',''),
(1397851370462687234,'邵阳猪血丸子','9fb8fa2d-4351-4d72-9131-53dd19d6584a.jpg',13800,'campus-06.jpg',1200,'猪血丸子切片，配蒜苗炒制','辣度'),
(1397851668262465537,'口味蛇','acab7eae-c65d-4b13-a3ef-46ff521341bd.png',16800,'campus-07.jpg',2200,'湘式红烧小份','辣度'),
(1397852391150759938,'辣子鸡丁','afc1af5f-d11b-45fd-a8a3-89fc9521bc61.jpg',8800,'campus-08.jpg',1200,'青红椒炒鸡丁','辣度'),
(1397853183287013378,'麻辣兔头','bfba9462-37ed-4bcf-b5a6-e8130a562053.jpg',19800,'campus-09.jpg',1200,'川味麻辣兔头，单只','辣度'),
(1397853709101740034,'蒜泥白肉','e41b5ff7-fe52-4814-bee6-f8e861c37d99.jpg',9800,'campus-10.jpg',1300,'蒜泥红油配白肉片','辣度'),
(1397853890262118402,'鱼香肉丝','cdc9f18d-bfd7-43ac-bd30-452e4d5e084f.jpg',3800,'campus-11.jpg',1100,'木耳胡萝卜炒肉丝','辣度'),
(1397854652581064706,'麻辣水煮鱼','fb9b7404-dbfd-4e0b-82f3-06926090a535.jpg',14800,'campus-12.jpg',1600,'麻辣鱼片小份','辣度'),
(1397854865672679425,'鱼香炒鸡蛋','014d3a61-754a-42ce-91e6-ccd318cc029b.jpg',2000,'campus-13.jpg',800,'鱼香汁炒蛋','辣度'),
(1397860242057375745,'脆皮烧鹅','267ce60f-6a2b-4a43-ba29-ac635aa98071.jpg',12800,'campus-14.jpg',1800,'广式烧鹅切件',''),
(1397860578738352129,'白切鸡','0ca25a1c-fff2-4a51-81e1-b985ac28f5ec.jpg',6600,'campus-15.jpg',1300,'姜葱蘸料配鸡肉',''),
(1397860792492666881,'烤乳猪','afc1af5f-d11b-45fd-a8a3-89fc9521bc61.jpg',38800,'campus-16.jpg',2200,'脆皮乳猪切片',''),
(1397860963880316929,'脆皮乳鸽','847efe88-16ed-4e5d-a03c-506ea6013dff.jpg',10800,'campus-17.jpg',2000,'乳鸽半只',''),
(1397861683434139649,'清蒸河鲜海鲜','880eaab0-46a6-426d-9c0b-b7d0a40ed488.jpg',38800,'campus-18.jpg',2200,'清蒸鱼虾拼盘小份',''),
(1397862198033297410,'老火靓汤','9fb8fa2d-4351-4d72-9131-53dd19d6584a.jpg',49800,'campus-19.jpg',800,'排骨萝卜汤',''),
(1397862477831122945,'上汤焗龙虾','acab7eae-c65d-4b13-a3ef-46ff521341bd.png',108800,'campus-20.jpg',3500,'上汤焗龙虾小份',''),
(1413342036832100354,'北冰洋','bfba9462-37ed-4bcf-b5a6-e8130a562053.jpg',500,'campus-21.jpg',400,'橙味汽水','温度'),
(1413384757047271425,'王老吉','dbe27fff-d74d-43a6-927d-11d6889782e4.jpg',500,'campus-22.jpg',400,'凉茶','温度'),
(1413385247889891330,'米饭','cdc9f18d-bfd7-43ac-bd30-452e4d5e084f.jpg',200,'campus-23.jpg',150,'白米饭一碗',''),
(1992564785988071426,'11111111111','e8d26c1d-2c7c-424f-9531-49169cf96a36.jpg',20000,'campus-24.jpg',500,'青椒炒土豆丝','辣度'),
(99901,'营养早餐套餐','breakfast_set.jpg',1500,'campus-25.jpg',700,'粥、鸡蛋、馒头与豆浆',''),
(99902,'精品商务套餐A','business_set_a.jpg',2800,'campus-26.jpg',1500,'鸡肉配蔬菜和米饭',''),
(99903,'精品商务套餐B','business_set_b.jpg',2800,'campus-27.jpg',1600,'牛肉配时蔬和米饭',''),
(99904,'香煎挪威鳕鱼','cod_fish.jpg',3800,'campus-28.jpg',2000,'香煎鳕鱼排',''),
(99905,'黑椒牛柳','beef_steak.jpg',3200,'campus-29.jpg',1600,'黑椒牛肉条',''),
(99906,'清炒有机时蔬','organic_veg.jpg',1500,'campus-30.jpg',500,'清炒小青菜',''),
(99907,'养生乌鸡汤','chicken_soup.jpg',1800,'campus-31.jpg',1000,'乌鸡炖汤',''),
(99908,'花胶鱼肚汤','fish_maw_soup.jpg',2500,'campus-32.jpg',1300,'金汤花胶',''),
(99909,'杂粮饭','multi_grain_rice.jpg',500,'campus-33.jpg',200,'杂粮饭一碗',''),
(99910,'全麦馒头','whole_wheat_bun.jpg',300,'campus-34.jpg',150,'全麦馒头一个','');
DELETE s FROM campus_seed s LEFT JOIN dish d ON d.id=s.id
 WHERE d.id IS NULL OR BINARY d.name<>BINARY s.old_name OR BINARY d.image<>BINARY s.old_image;
UPDATE dish d JOIN campus_seed s ON d.id=s.id SET d.image=s.photo, d.price=IF(d.price=s.old_price,s.price,d.price),d.description=s.intro;
UPDATE dish SET name='青椒土豆丝',category_id=1397844303408574465 WHERE id=1992564785988071426 AND name='11111111111' AND image='campus-24.jpg';
DELETE f FROM dish_flavor f JOIN campus_seed s ON f.dish_id=s.id WHERE f.name IN ('辣度','温度');
UPDATE dish_flavor f JOIN campus_seed s ON f.dish_id=s.id SET f.value='["无忌口","不要葱","不要蒜","不要香菜"]' WHERE f.name='忌口';
INSERT INTO dish_flavor(id,dish_id,name,value,create_time,update_time,create_user,update_user)
 SELECT 500000+ROW_NUMBER() OVER(ORDER BY id),id,flavor,IF(flavor='温度','["常温","冷藏"]','["微辣","中辣","特辣","不辣"]'),NOW(),NOW(),1,1
 FROM campus_seed WHERE flavor<>'';
DROP TEMPORARY TABLE campus_seed;

-- 修复旧儿童套餐跨窗口拼单。
INSERT INTO dish(id,name,category_id,merchant_id,canteen_id,price,image,description,stock,status,sort,create_time,update_time,create_user,update_user)
 SELECT 99501,'鸡丁时蔬拼盘',9992,4,canteen_id,1050,'campus-35.jpg','鸡丁配青菜、玉米与鸡蛋',999,1,5,NOW(),NOW(),1,1 FROM merchant WHERE id=4;
UPDATE setmeal SET price=1100,image='campus-35.jpg',description='鸡丁蔬菜拼盘与白米饭' WHERE id=1415580119015145474 AND name='儿童套餐A计划';
UPDATE setmeal_dish SET dish_id='99501',name='鸡丁时蔬拼盘',price=1050 WHERE id=1415580119052894209 AND setmeal_id='1415580119015145474';
DELETE FROM setmeal_dish WHERE id=1415580119061282817 AND setmeal_id='1415580119015145474';
UPDATE setmeal_dish SET price=150 WHERE id=1415580119069671426 AND setmeal_id='1415580119015145474';
UPDATE dish SET image='campus-37.jpg' WHERE name='答辩·宫保鸡丁饭' AND image='';
UPDATE dish SET image='campus-38.jpg' WHERE name='答辩·番茄鸡蛋饭' AND image='';
UPDATE dish SET image='campus-39.jpg' WHERE name='答辩·清炒时蔬' AND image='';
UPDATE setmeal SET image='campus-40.jpg' WHERE name='答辩·鸡丁饭配时蔬套餐' AND image='';
UPDATE dish SET image='campus-41.jpg' WHERE name='答辩·番茄鸡蛋面' AND image='';
UPDATE dish SET image='campus-42.jpg' WHERE name='答辩·红烧牛肉面' AND image='';
UPDATE dish SET image='campus-43.jpg' WHERE name='答辩·酸梅汤' AND image='';
INSERT INTO dish_flavor(id,dish_id,name,value,create_time,update_time,create_user,update_user)
 SELECT 500090,id,'温度','["常温","去冰","少冰","多冰"]',NOW(),NOW(),1,1 FROM dish d WHERE name='答辩·酸梅汤'
 AND NOT EXISTS(SELECT 1 FROM dish_flavor f WHERE f.dish_id=d.id AND f.name='温度');
UPDATE user SET student_no=CONCAT('90',RIGHT(phone,8)) WHERE name IN ('答辩·正常余额学生','答辩·余额不足学生') AND phone LIKE '190%';
COMMIT;
