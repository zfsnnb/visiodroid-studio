(function(){
  if (window.VDSNative) return;
  window.VDSNative = {
    call: function(request) {
      return new Promise(function(resolve){
        try {
          var host = window.VDSNativeHost;
          if (!host || typeof host.call !== 'function') {
            return resolve({ ok: false, error: { code: 'NATIVE_MODULE_UNAVAILABLE', message: 'C 原生桥接仅支持编译打包 APK' } });
          }
          var payload = (typeof request === 'string') ? request : JSON.stringify(request);
          var raw = host.call(payload);
          var data = (typeof raw === 'string') ? JSON.parse(raw) : raw;
          resolve(data);
        } catch (e) {
          resolve({ ok: false, error: { code: 'NATIVE_MODULE_CALL_FAILED', message: String((e && e.message) || e) } });
        }
      });
    }
  };
})();