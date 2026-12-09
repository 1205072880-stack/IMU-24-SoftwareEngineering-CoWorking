package com.java_project.reggie.forum;

import com.java_project.reggie.common.R;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@Order(0)
@RestControllerAdvice(assignableTypes = {ForumController.class, ForumAdminController.class})
class ForumErrors {
    @ExceptionHandler(ForumException.class)
    public ResponseEntity<R<Void>> forum(ForumException problem) {
        return ResponseEntity.status(problem.getStatus()).body(R.error(problem.getMessage()));
    }

    @ExceptionHandler({ServletRequestBindingException.class, HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class})
    public ResponseEntity<R<Void>> invalidRequest(Exception problem) {
        return ResponseEntity.badRequest().body(R.error("提交的数据格式不正确"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<R<Void>> tooLarge(MaxUploadSizeExceededException problem) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(R.error("图片过大，请缩小后重试"));
    }
}
