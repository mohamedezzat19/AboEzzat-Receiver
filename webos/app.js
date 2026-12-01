(function () {
  "use strict";
  var status = document.getElementById("status");
  document.getElementById("about").addEventListener("click", function () {
    status.textContent = "أبو عزت ريسيفر — إصدار LG تجريبي. محرك الاستقبال والتشغيل والتوافق مع بروتوكول Cast لم يتم تفعيله بعد.";
  });
  document.getElementById("help").addEventListener("click", function () {
    status.textContent = "يلزم أن يكون التلفزيون وجهاز الإرسال على الشبكة المحلية نفسها. سيُضاف الاقتران الآمن واكتشاف الأجهزة بعد تنفيذ طبقة توافق webOS واختبارها.";
  });
  document.addEventListener("keydown", function (event) {
    if (event.key === "Backspace" || event.key === "Escape") {
      status.textContent = "أبو عزت ريسيفر — استخدم أزرار الشاشة للتنقل.";
    }
  });
}());
