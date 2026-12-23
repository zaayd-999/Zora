package com.zora.zora.database.oracle.rman.exception;

import java.io.IOException;
public class RmanException extends IOException {
 public RmanException(String message) { super(message); }
 public RmanException(String message, Throwable cause) { super(message, cause); }
}
