package com.expmart_back.backend.common;

import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Every error is sent as JSON, with a message to show the user in "detail". */
@RestControllerAdvice
class ErrorHandler extends ResponseEntityExceptionHandler {

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ex.getBody().setDetail(ex.getFieldErrors()
			.stream()
			.map((error) -> error.getDefaultMessage())
			.sorted()
			.collect(Collectors.joining(". ")));
		return handleExceptionInternal(ex, ex.getBody(), headers, status, request);
	}

}
