<template>
  <div class="app-container">
    <el-card shadow="never" class="main-card">
      <template #header>
        <div class="card-header">
          <div class="header-left">
            <div class="page-title">菜品管理</div>
          </div>
          <div class="header-right">
            <el-input 
              v-model="queryParams.name" 
              placeholder="搜索菜品名称" 
              prefix-icon="Search" 
              style="width: 200px" 
              clearable 
              @keyup.enter="handleSearch" 
            />
            <el-select 
              v-model="queryParams.categoryId" 
              placeholder="全部分类" 
              style="width: 140px; margin-left: 12px;" 
              clearable
              @change="handleSearch"
            >
              <el-option v-for="cat in categoryList" :key="cat.id" :label="cat.name" :value="cat.id" />
            </el-select>
            <el-button type="primary" icon="Search" @click="handleSearch" style="margin-left: 12px;">查询</el-button>
            <el-button icon="Refresh" @click="handleReset">重置</el-button>
            <el-divider direction="vertical" />
            <el-button type="primary" icon="Plus" class="add-btn" @click="handleAdd">新建菜品</el-button>
          </div>
        </div>
      </template>

      <!-- 批量操作工具栏 -->
      <transition name="el-zoom-in-top">
        <div v-if="selectedRows.length > 0" class="batch-toolbar">
          <div class="batch-left">
            <el-icon class="batch-icon"><List /></el-icon>
            <span class="selected-info">已选择 <span class="num">{{ selectedRows.length }}</span> 项</span>
            <el-divider direction="vertical" />
            <el-button link type="primary" @click="clearSelection">取消选择</el-button>
          </div>
          <div class="batch-right">
            <el-button-group>
              <el-button type="success" plain size="small" @click="handleBatchStatus(1)">
                <el-icon><Top /></el-icon> 批量上架
              </el-button>
              <el-button type="warning" plain size="small" @click="handleBatchStatus(0)">
                <el-icon><Bottom /></el-icon> 批量下架
              </el-button>
            </el-button-group>
          </div>
        </div>
      </transition>

      <el-table 
        ref="tableRef"
        :data="tableData" 
        v-loading="loading" 
        style="width: 100%"
        :header-cell-style="{ background: '#f8f9fa', color: '#606266' }"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="55" />
        <el-table-column prop="image" label="图片" width="100">
          <template #default="{ row }">
            <el-image 
              style="width: 60px; height: 60px; border-radius: 8px;" 
              :src="getImageUrl(row.image)" 
              :preview-src-list="[getImageUrl(row.image)]"
              fit="cover"
            >
              <template #error>
                <div class="image-slot">
                  <el-icon><Picture /></el-icon>
                </div>
              </template>
            </el-image>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="菜品名称" min-width="120" />
        <el-table-column prop="categoryName" label="分类" width="120">
          <template #default="{ row }">
            <el-tag effect="plain">{{ row.categoryName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="price" label="价格" width="120">
          <template #default="{ row }">
            <span class="price-text">¥{{ (row.price / 100).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-switch 
              v-model="row.status" 
              :active-value="1" 
              :inactive-value="0"
              active-color="#13ce66"
              @change="handleStatusChange(row)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="updateTime" label="最后更新" width="180" />
        <el-table-column label="操作" width="180" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="handleEdit(row)">编辑</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-container">
        <el-pagination
          v-model:current-page="queryParams.page"
          v-model:page-size="queryParams.pageSize"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          :total="total"
          @size-change="fetchData"
          @current-change="fetchData"
        />
      </div>
    </el-card>

    <!-- Add/Edit Dialog -->
    <el-dialog 
      v-model="dialogVisible" 
      :title="dialogTitle" 
      width="700px"
      :close-on-click-modal="false"
    >
      <el-form 
        ref="formRef" 
        :model="formData" 
        :rules="formRules" 
        label-width="100px"
      >
        <el-form-item label="菜品名称" prop="name">
          <el-input v-model="formData.name" placeholder="请输入菜品名称" />
        </el-form-item>
        <el-form-item label="菜品分类" prop="categoryId">
          <el-select v-model="formData.categoryId" placeholder="请选择菜品分类" style="width: 100%">
            <el-option v-for="cat in categoryList" :key="cat.id" :label="cat.name" :value="cat.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="菜品价格" prop="price">
          <el-input-number 
            v-model="formData.price" 
            :min="0" 
            :precision="2"
            :step="0.1"
            placeholder="请输入价格"
            controls-position="right"
            style="width: 100%"
          />
          <span style="margin-left: 10px; color: #909399;">元</span>
        </el-form-item>
        <el-form-item label="菜品图片" prop="image">
          <el-upload
            class="dish-uploader"
            :action="uploadUrl"
            :show-file-list="false"
            :on-success="handleUploadSuccess"
            :before-upload="beforeUpload"
          >
            <img v-if="formData.image" :src="getImageUrl(formData.image)" class="dish-image" />
            <el-icon v-else class="dish-uploader-icon"><Plus /></el-icon>
          </el-upload>
          <div style="margin-left:16px">
            <el-select filterable placeholder="或搜索内置配图" style="width:180px"
              :model-value="menuPhotos.find(photo => photo.file === formData.image)?.file"
              @change="formData.image = $event">
              <el-option v-for="photo in menuPhotos" :key="photo.file" :label="photo.label" :value="photo.file" />
            </el-select>
            <div class="upload-tip">可上传自己的图片，最大 2 MB</div>
          </div>
        </el-form-item>
        <el-form-item label="口味选项">
          <div class="option-editor">
            <div class="presets">
              <el-button size="small" v-for="(values,name) in presets" :key="name" :disabled="formData.flavors.some(f=>f.name===name)" @click="addOption(name,values)">+ {{ name }}</el-button>
              <el-button size="small" @click="addOption('',[])">+ 自定义</el-button>
            </div>
            <div class="option-group" v-for="(item,index) in formData.flavors" :key="index">
              <el-input v-model.trim="item.name" maxlength="8" placeholder="分组名" aria-label="口味分组" />
              <el-select v-model="item.items" multiple filterable allow-create default-first-option :multiple-limit="12" placeholder="输入选项后按回车">
                <el-option v-for="v in presets[item.name] || []" :key="v" :label="v" :value="v" />
              </el-select>
              <el-button type="danger" link @click="formData.flavors.splice(index,1)">移除组</el-button>
            </div>
            <small>点 × 删除单项，输入后按回车添加。首项为学生默认选项。</small>
          </div>
        </el-form-item>
        <el-form-item label="菜品描述" prop="description">
          <el-input 
            v-model="formData.description" 
            type="textarea" 
            :rows="3"
            placeholder="请输入菜品描述"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status" v-if="isEdit">
          <el-radio-group v-model="formData.status">
            <el-radio :label="1">在售</el-radio>
            <el-radio :label="0">停售</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="handleSubmit" :loading="submitLoading">
            确定
          </el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { getDishPage, changeDishStatus, deleteDish, addDish, updateDish, getDishById } from '@/api/dish'
import { getCategoryList } from '@/api/category'
import { getMerchantByEmployeeId } from '@/api/merchant'
import { getImageUrl } from '@/api/common'
import { ElMessage } from 'element-plus'

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const categoryList = ref([])
const dialogVisible = ref(false)
const presets = { 辣度: ['微辣','中辣','特辣','不辣'], 温度: ['常温','热饮','去冰','少冰','多冰'], 忌口: ['无忌口','不要葱','不要蒜','不要香菜'] }
function addOption(name,items) {
  if (formData.flavors.length >= 4) return ElMessage.warning("最多四组口味")
  formData.flavors.push({ name, items: [...items] })
}
const submitLoading = ref(false)
const formRef = ref(null)
const tableRef = ref(null)
const isEdit = ref(false)
const currentMerchantId = ref(null)

// 批量操作相关
const selectedRows = ref([])

// 上传地址
// 顺序对应后端内置配图 campus-01.jpg 至 campus-48.jpg。
const menuPhotos = [
  "辣子鸡", "毛氏红烧肉", "组庵鱼翅", "霸王别姬", "全家福", "邵阳猪血丸子",
  "口味蛇", "辣子鸡丁", "麻辣兔头", "蒜泥白肉", "鱼香肉丝", "麻辣水煮鱼",
  "鱼香炒鸡蛋", "脆皮烧鹅", "白切鸡", "烤乳猪", "脆皮乳鸽", "清蒸河鲜海鲜",
  "老火靓汤", "上汤焗龙虾", "北冰洋", "王老吉", "米饭", "青椒土豆丝",
  "营养早餐套餐", "精品商务套餐A", "精品商务套餐B", "香煎挪威鳕鱼", "黑椒牛柳", "清炒有机时蔬",
  "养生乌鸡汤", "花胶鱼肚汤", "杂粮饭", "全麦馒头", "鸡丁时蔬拼盘", "蛋炒饭",
  "宫保鸡丁饭", "番茄鸡蛋饭", "清炒时蔬", "鸡丁饭配时蔬套餐", "番茄鸡蛋面", "红烧牛肉面",
  "酸梅汤", "番茄炒蛋", "豆浆", "番茄牛腩", "麻婆豆腐", "扬州炒饭",
].map((label, index) => ({
  label, file: 'campus-' + String(index + 1).padStart(2, '0') + '.jpg'
}))

const uploadUrl = import.meta.env.VITE_API_BASE_URL ? 
  `${import.meta.env.VITE_API_BASE_URL}/common/upload` : 
  '/api/common/upload'

const queryParams = reactive({
  page: 1,
  pageSize: 10,
  name: '',
  categoryId: null
})

const formData = reactive({
  id: null,
  name: '',
  categoryId: null,
  merchantId: null,
  price: 0,
  image: '',
  description: '',
  flavors: [],
  status: 1
})

const dialogTitle = computed(() => isEdit.value ? '编辑菜品' : '新建菜品')

const formRules = {
  name: [
    { pattern: /[^\s\u200b-\u200d\ufeff]/u, message: "名称不能只包含空格", trigger: "blur" },
    { required: true, message: '请输入菜品名称', trigger: 'blur' },
    { min: 2, max: 50, message: '菜品名称长度在2-50个字符', trigger: 'blur' }
  ],
  categoryId: [{ required: true, message: '请选择菜品分类', trigger: 'change' }],
  price: [{ required: true, message: '请输入菜品价格', trigger: 'blur' }],

}

// 获取分类列表
const fetchCategoryList = async () => {
  try {
    const res = await getCategoryList({ type: 1 }) // type=1表示菜品分类
    if (res.code === 1) {
      categoryList.value = res.data
    }
  } catch (err) {
    console.error(err)
  }
}

// 获取数据
const fetchData = async () => {
  loading.value = true
  try {
    const res = await getDishPage({
      page: queryParams.page,
      pagesize: queryParams.pageSize,
      name: queryParams.name,
      categoryId: queryParams.categoryId
    })
    if (res.code === 1) {
      tableData.value = res.data.records
      total.value = res.data.total
    }
  } catch (err) {
    console.error(err)
    ElMessage.error('获取数据失败')
  } finally {
    loading.value = false
  }
}

const handleStatusChange = async (row) => {
  try {
    const res = await changeDishStatus(row.status, [row.id])
    if (res.code === 1) {
      ElMessage.success('状态更新成功')
    } else {
      row.status = row.status === 1 ? 0 : 1 // revert
      ElMessage.error(res.msg || '状态更新失败')
    }
  } catch (err) {
    row.status = row.status === 1 ? 0 : 1 // revert
    ElMessage.error('状态更新失败')
  }
}

const handleDelete = async (row) => {
  try {
    const res = await deleteDish([row.id])
    if (res.code === 1) {
      ElMessage.success('删除成功')
      fetchData()
    } else {
      ElMessage.error(res.msg || '删除失败')
    }
  } catch (err) {
    console.error(err)
    ElMessage.error('删除失败')
  }
}

const handleAdd = () => {
  isEdit.value = false
  resetForm()
  dialogVisible.value = true
}

const handleEdit = async (row) => {
  isEdit.value = true
  try {
    const res = await getDishById(row.id)
    if (res.code === 1) {
      Object.assign(formData, {
        id: res.data.id,
        name: res.data.name,
        categoryId: res.data.categoryId,
        merchantId: res.data.merchantId || currentMerchantId.value, // 使用菜品的merchantId或当前商家ID
        price: res.data.price / 100, // 分转元
        image: res.data.image,
        description: res.data.description,
        status: res.data.status,
        flavors: (res.data.flavors || []).map(f=>({name:f.name,items:JSON.parse(f.value)}))
      })
      dialogVisible.value = true
    }
  } catch (err) {
    console.error(err)
    ElMessage.error('获取菜品详情失败')
  }
}

// 图片上传成功
const handleUploadSuccess = (response) => {
  if (response.code === 1) {
    formData.image = response.data
    ElMessage.success('图片上传成功')
  } else {
    ElMessage.error(response.msg || '图片上传失败')
  }
}

// 上传前校验
const beforeUpload = (file) => {
  const isImage = file.type.startsWith('image/')
  const isLt2M = file.size / 1024 / 1024 < 2

  if (!isImage) {
    ElMessage.error('只能上传图片文件!')
    return false
  }
  if (!isLt2M) {
    ElMessage.error('图片大小不能超过 2MB!')
    return false
  }
  return true
}

// 查询按钮
const handleSearch = () => {
  queryParams.page = 1
  fetchData()
}

// 重置按钮
const handleReset = () => {
  queryParams.name = ''
  queryParams.categoryId = null
  queryParams.page = 1
  fetchData()
}

// ========== 批量操作方法 ==========

// 处理表格选择变化
const handleSelectionChange = (selection) => {
  selectedRows.value = selection
}

// 清空选择
const clearSelection = () => {
  tableRef.value?.clearSelection()
  selectedRows.value = []
}

// 批量修改状态（上架/下架）
const handleBatchStatus = async (status) => {
  if (selectedRows.value.length === 0) {
    ElMessage.warning('请先选择要操作的菜品')
    return
  }
  
  const ids = selectedRows.value.map(row => row.id)
  const statusText = status === 1 ? '上架' : '下架'
  
  try {
    loading.value = true
    const res = await changeDishStatus(status, ids)
    if (res.code === 1) {
      ElMessage.success(`批量${statusText}成功`)
      clearSelection()
      await fetchData()
    } else {
      ElMessage.error(res.msg || `批量${statusText}失败`)
    }
  } catch (err) {
    console.error(err)
    ElMessage.error(`批量${statusText}失败`)
  } finally {
    loading.value = false
  }
}

// 批量删除
const handleBatchDelete = async () => {
  if (selectedRows.value.length === 0) {
    ElMessage.warning('请先选择要删除的菜品')
    return
  }
  
  const ids = selectedRows.value.map(row => row.id)
  
  try {
    loading.value = true
    const res = await deleteDish(ids)
    if (res.code === 1) {
      ElMessage.success(`成功删除 ${ids.length} 个菜品`)
      clearSelection()
      await fetchData()
    } else {
      ElMessage.error(res.msg || '批量删除失败')
    }
  } catch (err) {
    console.error(err)
    ElMessage.error('批量删除失败')
  } finally {
    loading.value = false
  }
}

// 提交表单
const handleSubmit = async () => {
  if (!formRef.value) return
  
  await formRef.value.validate(async (valid) => {
    if (valid) {
      submitLoading.value = true
      try {
        const submitData = {
          ...formData,
          flavors: formData.flavors.map(f=>({name:f.name,value:JSON.stringify(f.items)})),
          price: Math.round(formData.price * 100) // 元转分
        }
        
        let res
        if (isEdit.value) {
          res = await updateDish(submitData)
        } else {
          res = await addDish(submitData)
        }
        
        if (res.code === 1) {
          ElMessage.success(isEdit.value ? '编辑成功' : '新建成功')
          dialogVisible.value = false
          fetchData()
        } else {
          ElMessage.error(res.msg || '操作失败')
        }
      } catch (err) {
        console.error(err)
        ElMessage.error('操作失败')
      } finally {
        submitLoading.value = false
      }
    }
  })
}

// 获取当前商家信息
const fetchMerchantInfo = async () => {
  try {
    const userInfo = JSON.parse(localStorage.getItem('userInfo') || '{}')
    const employeeId = userInfo.id
    
    if (employeeId) {
      const res = await getMerchantByEmployeeId(employeeId)
      if (res.code === 1) {
        currentMerchantId.value = res.data.id
        formData.merchantId = res.data.id
      }
    }
  } catch (err) {
    console.error('获取商家信息失败:', err)
  }
}

// 重置表单
const resetForm = () => {
  Object.assign(formData, {
    id: null,
    name: '',
    categoryId: null,
    merchantId: currentMerchantId.value, // 保持商家ID
    price: 0,
    image: '',
    description: '',
    flavors: [],
    status: 1
  })
  formRef.value?.clearValidate()
}

onMounted(() => {
  fetchCategoryList()
  fetchMerchantInfo() // 获取商家信息
  fetchData()
})
</script>

<style scoped lang="scss">
.option-editor { width:100%; display:grid; gap:8px; }
.option-editor small { color:#526681; line-height:1.5; }
.option-group { display:grid; grid-template-columns:86px minmax(0,1fr) auto; gap:8px; }
.presets { display:flex; flex-wrap:wrap; gap:6px; }
.presets .el-button {margin:0}
.app-container {
  padding: 20px;
}

.main-card {
  border-radius: 8px;
  
  :deep(.el-card__header) {
    padding: 16px 20px;
    border-bottom: 1px solid #ebeef5;
  }
  
  :deep(.el-card__body) {
    padding: 20px;
  }
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  
  .header-left {
    .page-title {
      font-size: 18px;
      font-weight: 600;
      color: #303133;
      position: relative;
      padding-left: 12px;
      
      &::before {
        content: '';
        position: absolute;
        left: 0;
        top: 50%;
        transform: translateY(-50%);
        width: 4px;
        height: 16px;
        background: var(--primary-color);
        border-radius: 2px;
      }
    }
  }
  
  .header-right {
    display: flex;
    align-items: center;
    
    .add-btn {
      background: linear-gradient(to right, #4f46e5, #6366f1);
      border: none;
      
      &:hover {
        opacity: 0.9;
        transform: translateY(-1px);
      }
    }
  }
}

.batch-toolbar {
  margin-bottom: 16px;
  padding: 12px 20px;
  background: #f0f9ff;
  border: 1px solid #bae6fd;
  border-radius: 6px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  
  .batch-left {
    display: flex;
    align-items: center;
    color: #606266;
    
    .batch-icon {
      font-size: 18px;
      color: var(--primary-color);
      margin-right: 8px;
    }
    
    .selected-info {
      font-size: 14px;
      
      .num {
        color: var(--primary-color);
        font-weight: bold;
        font-size: 16px;
        margin: 0 4px;
      }
    }
  }
}

.price-text {
  color: #f56c6c;
  font-weight: bold;
  font-family: DIN, -apple-system, BlinkMacSystemFont, sans-serif;
}

.image-slot {
  display: flex;
  justify-content: center;
  align-items: center;
  width: 100%;
  height: 100%;
  background: #f5f7fa;
  color: #909399;
  font-size: 20px;
}

.pagination-container {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}

.dish-uploader {
  :deep(.el-upload) {
    border: 1px dashed #d9d9d9;
    border-radius: 6px;
    cursor: pointer;
    position: relative;
    overflow: hidden;
    transition: all 0.2s;

    &:hover {
      border-color: var(--primary-color);
    }
  }

  .dish-image {
    width: 178px;
    height: 178px;
    display: block;
    object-fit: cover;
  }

  .dish-uploader-icon {
    font-size: 28px;
    color: #8c939d;
    width: 178px;
    height: 178px;
    text-align: center;
    line-height: 178px;
  }
}

.upload-tip {
  font-size: 12px;
  color: #909399;
  margin-top: 8px;
}
</style>
