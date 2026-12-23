/// Outcome of an API request, carrying either a payload or a failure.
sealed class ApiResult<T> {
  /// Creates an API result.
  const ApiResult();
}

/// Result of a call that succeeded, carrying its payload.
class ApiSuccess<T> extends ApiResult<T> {
  /// Creates a successful result carrying [data].
  const ApiSuccess(this.data);

  /// Decoded payload returned by the request.
  final T data;

  @override
  String toString() => 'ApiSuccess($data)';
}

/// Result of a call that failed, carrying the message and the HTTP status.
class ApiFailure<T> extends ApiResult<T> {
  /// Creates a failed result with an optional [error] message and HTTP [statusCode].
  const ApiFailure([this.error, this.statusCode]);

  /// Error message or HTTP reason phrase, if available.
  final String? error;

  /// HTTP status code returned by the server, if a response was received.
  final int? statusCode;

  @override
  String toString() => 'ApiFailure($statusCode: $error)';
}
