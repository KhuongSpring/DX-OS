// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.core.exception;

import HaUI.ImplSolution.dxos.core.api.dto.ApiResponse;
import HaUI.ImplSolution.dxos.core.api.exception.ActionNotAllowedException;
import HaUI.ImplSolution.dxos.core.api.exception.CheckUnavailableException;
import HaUI.ImplSolution.dxos.core.api.exception.InvalidStateException;
import HaUI.ImplSolution.dxos.core.api.exception.PokaYokeViolationException;
import HaUI.ImplSolution.dxos.core.api.exception.ResourceNotFoundException;
import HaUI.ImplSolution.dxos.core.audit.AuditService;
import HaUI.ImplSolution.dxos.core.storage.ScannerUnavailableException;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  private final AuditService auditService;

  public GlobalExceptionHandler(AuditService auditService) {
    this.auditService = auditService;
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
    String message =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + defaultMessage(error))
            .collect(Collectors.joining(", "));
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(ApiResponse.error("ERR_VALIDATION", message));
  }

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException ex) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiResponse.error("ERR_NOT_FOUND", ex.getMessage()));
  }

  // A path no controller of the running app serves, such as a route of another app.
  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException ex) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiResponse.error("ERR_NOT_FOUND", "Không tìm thấy đường dẫn này"));
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<ApiResponse<Void>> handleUnsupportedMediaType(
      HttpMediaTypeNotSupportedException ex) {
    return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
        .body(
            ApiResponse.error(
                "ERR_UNSUPPORTED_MEDIA_TYPE", "Định dạng nội dung yêu cầu không được hỗ trợ"));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ApiResponse<Void>> handleMethodNotAllowed(
      HttpRequestMethodNotSupportedException ex) {
    return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
        .body(ApiResponse.error("ERR_METHOD_NOT_ALLOWED", "Phương thức không được hỗ trợ"));
  }

  @ExceptionHandler({
    MissingServletRequestPartException.class,
    HttpMessageNotReadableException.class
  })
  public ResponseEntity<ApiResponse<Void>> handleUnreadableRequest(Exception ex) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(ApiResponse.error("ERR_BAD_REQUEST", "Nội dung yêu cầu thiếu hoặc không hợp lệ"));
  }

  // A file past spring.servlet.multipart.max-file-size, refused before any controller runs.
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiResponse<Void>> handleUploadTooLarge(MaxUploadSizeExceededException ex) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(ApiResponse.error("ERR_PAYLOAD_TOO_LARGE", "The file is too large"));
  }

  @ExceptionHandler(InvalidStateException.class)
  public ResponseEntity<ApiResponse<Map<String, String>>> handleInvalidState(
      InvalidStateException ex) {
    auditService.recordAdminFailure(HttpStatus.CONFLICT.value(), ex);
    Map<String, String> data = ex.getReason() == null ? null : Map.of("reason", ex.getReason());
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiResponse.error("ERR_INVALID_STATE", ex.getMessage(), data));
  }

  @ExceptionHandler(ScannerUnavailableException.class)
  public ResponseEntity<ApiResponse<Void>> handleScannerUnavailable(
      ScannerUnavailableException ex) {
    log.warn("Virus scanner unavailable: {}", ex.getMessage());
    auditService.recordServerError(HttpStatus.SERVICE_UNAVAILABLE.value(), ex);
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ApiResponse.error(
                "ERR_SCAN_UNAVAILABLE",
                "Files cannot be checked right now, please try again later"));
  }

  @ExceptionHandler(CheckUnavailableException.class)
  public ResponseEntity<ApiResponse<Map<String, String>>> handleCheckUnavailable(
      CheckUnavailableException ex) {
    log.warn("Action check unavailable: {}", ex.getMessage());
    auditService.recordServerError(HttpStatus.SERVICE_UNAVAILABLE.value(), ex);
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ApiResponse.error(
                "ERR_CHECK_UNAVAILABLE",
                "The action cannot be checked right now, please try again later",
                Map.of("reason", "CHECK_UNAVAILABLE")));
  }

  @ExceptionHandler(PokaYokeViolationException.class)
  public ResponseEntity<ApiResponse<Map<String, Object>>> handlePokaYoke(
      PokaYokeViolationException ex) {
    auditService.recordAdminFailure(HttpStatus.UNPROCESSABLE_ENTITY.value(), ex);
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("errorCode", ex.getErrorCode());
    data.putAll(ex.getData());
    return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
        .body(ApiResponse.error(ex.getErrorCode(), ex.getMessage(), data));
  }

  @ExceptionHandler({
    ObjectOptimisticLockingFailureException.class,
    OptimisticLockException.class,
    PessimisticLockException.class,
    PessimisticLockingFailureException.class,
    LockTimeoutException.class
  })
  public ResponseEntity<ApiResponse<Void>> handleOptimisticLock(Exception ex) {
    auditService.recordAdminFailure(HttpStatus.CONFLICT.value(), ex);
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiResponse.error(
                "ERR_CONCURRENT_MODIFICATION",
                "The record was modified by someone else, reload and try again"));
  }

  @ExceptionHandler(ActionNotAllowedException.class)
  public ResponseEntity<ApiResponse<Map<String, String>>> handleActionNotAllowed(
      ActionNotAllowedException ex) {
    Map<String, String> data = null;
    if (ex.getReason() != null) {
      data = new LinkedHashMap<>();
      data.put("reason", ex.getReason());
      if (ex.getCode() != null) {
        data.put("code", ex.getCode());
      }
    }
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(ApiResponse.error("ERR_ACTION_NOT_ALLOWED", ex.getMessage(), data));
  }

  @ExceptionHandler(KeycloakAdminException.class)
  public ResponseEntity<ApiResponse<Void>> handleKeycloakAdmin(KeycloakAdminException ex) {
    log.warn("Keycloak admin call failed: {}", ex.getMessage());
    auditService.recordServerError(HttpStatus.BAD_GATEWAY.value(), ex);
    // Keycloak answered but refused the service account: a setup problem, not an outage.
    if (ex.getCause() instanceof RestClientResponseException cause
        && (cause.getStatusCode().value() == 401 || cause.getStatusCode().value() == 403)) {
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
          .body(
              ApiResponse.error(
                  "ERR_ACCOUNT_SERVICE_DENIED",
                  "Account service refused the request, check the roles of the service account"));
    }
    return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
        .body(
            ApiResponse.error(
                "ERR_ACCOUNT_SERVICE_UNAVAILABLE",
                "Account service is unavailable, please try again later"));
  }

  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException ex) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(ApiResponse.error("ERR_BAD_CREDENTIALS", "Sai tên đăng nhập hoặc mật khẩu"));
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
    auditService.recordDenial("ACCESS_DENIED");
    // @PreAuthorize ném exception này ngay trong lời gọi controller (AOP method security),
    // khác với vi phạm rule ở authorizeHttpRequests (đã xử lý bởi RestAccessDeniedHandler).
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(ApiResponse.error("ERR_FORBIDDEN", "Không đủ quyền thực hiện thao tác này"));
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
      MethodArgumentTypeMismatchException ex) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(ApiResponse.error("ERR_BAD_REQUEST", "Invalid value for " + ex.getName()));
  }

  @ExceptionHandler(MissingServletRequestParameterException.class)
  public ResponseEntity<ApiResponse<Void>> handleMissingParameter(
      MissingServletRequestParameterException ex) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(ApiResponse.error("ERR_BAD_REQUEST", "Missing parameter " + ex.getParameterName()));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(ApiResponse.error("ERR_BAD_REQUEST", ex.getMessage()));
  }

  // A client that closes its page ends the stream it opened; that is not a server error.
  @ExceptionHandler(AsyncRequestNotUsableException.class)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void handleClientDisconnect(AsyncRequestNotUsableException ex) {
    log.debug("Client disconnected: {}", ex.getMessage());
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
    log.error("Unhandled exception", ex);
    auditService.recordServerError(HttpStatus.INTERNAL_SERVER_ERROR.value(), ex);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(ApiResponse.error("ERR_INTERNAL", "Internal server error"));
  }

  private static String defaultMessage(FieldError error) {
    return error.getDefaultMessage() != null ? error.getDefaultMessage() : "Invalid value";
  }
}
