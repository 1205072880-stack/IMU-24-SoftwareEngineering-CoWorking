# ============================================
# 构建阶段
# ============================================
FROM docker.m.daocloud.io/library/node:22-alpine AS builder

WORKDIR /app/merchant

COPY merchant/package*.json ./
RUN npm ci --registry=https://registry.npmmirror.com

COPY merchant/ ./
COPY shared/ /app/shared/
RUN npm run build

# ============================================
# 运行阶段
# ============================================
FROM docker.m.daocloud.io/library/nginx:alpine

# 设置时区
RUN apk add --no-cache tzdata \
    && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone

# 复制构建产物
COPY --from=builder /app/merchant/dist /usr/share/nginx/html

# 复制nginx配置
COPY merchant/nginx.conf /etc/nginx/conf.d/default.conf

# 暴露端口
EXPOSE 80

# 健康检查
HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD wget --quiet --tries=1 --spider http://localhost/ || exit 1

# 启动nginx
CMD ["nginx", "-g", "daemon off;"]
