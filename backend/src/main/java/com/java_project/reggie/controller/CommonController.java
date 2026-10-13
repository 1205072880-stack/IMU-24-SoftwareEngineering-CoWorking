package com.java_project.reggie.controller;
import com.java_project.reggie.common.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import javax.servlet.http.HttpServletResponse;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** 本地图片存储：只接受图片和单个文件名，不接受目录路径。 */
@RestController
@RequestMapping("/common")
public class CommonController {
 private final Path root;
 public CommonController(@Value("${reggie.path}") String base) {root=Paths.get(base).toAbsolutePath().normalize();}
 @PostMapping("/upload")
 public R<String> upload(MultipartFile file) throws IOException {
  if(BaseContext.getThreadLocal()==null) throw new CustomException("请先登录");
  if(file==null || file.isEmpty() || file.getSize()>2*1024*1024) throw new CustomException("图片不能为空且不能超过2MB");
  String name=file.getOriginalFilename();
  String ext=name==null?"":name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
  if(!Arrays.asList("jpg","jpeg","png","gif").contains(ext)) throw new CustomException("只允许JPG、PNG或GIF图片");
  try(InputStream stream=file.getInputStream()) {if(ImageIO.read(stream)==null) throw new CustomException("图片内容无效");}
  Files.createDirectories(root);String stored=UUID.randomUUID()+"."+ext;
  try(InputStream stream=file.getInputStream()) {Files.copy(stream,root.resolve(stored));}
  return R.success(stored);
 }
 @GetMapping("/download")
 public void download(String name,HttpServletResponse response) throws IOException {
  if(name==null || name.contains("..") || !name.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,180}\\.(?i:jpg|jpeg|png|gif|webp)")) {response.setStatus(400);return;}
  Path file=root.resolve(name).normalize();
  if(!file.startsWith(root)) {response.setStatus(400);return;}
  InputStream stream;
  if(Files.isRegularFile(file) && file.toRealPath().startsWith(root.toRealPath())) stream=Files.newInputStream(file);
  else {
   ClassPathResource resource=new ClassPathResource("food_img/"+name);
   if(!resource.exists()) {response.setStatus(404);return;}
   stream=resource.getInputStream();
  }
  String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
  response.setContentType("image/"+(ext.equals("jpg")?"jpeg":ext));response.setHeader("X-Content-Type-Options","nosniff");
  try(InputStream in=stream) {byte[] bytes=new byte[8192];int n;while((n=in.read(bytes))!=-1) response.getOutputStream().write(bytes,0,n);}
 }
}
