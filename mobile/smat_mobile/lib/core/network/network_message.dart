import 'dart:async';
import 'dart:io';

import 'package:http/http.dart' as http;

String networkMessage(Object? error) {
  if (error is http.ClientException || error is SocketException) {
    return 'Không thể kết nối máy chủ. Hãy kiểm tra mạng và thử lại.';
  }
  if (error is TimeoutException) {
    return 'Máy chủ phản hồi chậm. Hãy thử lại.';
  }
  return error.toString().replaceFirst('Exception: ', '');
}
