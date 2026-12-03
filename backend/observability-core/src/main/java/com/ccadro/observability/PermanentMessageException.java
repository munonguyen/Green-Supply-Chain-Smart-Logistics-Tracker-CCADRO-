package com.ccadro.observability;

public final class PermanentMessageException extends RuntimeException {
  public PermanentMessageException(String message, Throwable cause) {
    super(message, cause);
  }
}
