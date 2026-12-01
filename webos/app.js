(function () {
  "use strict";
  var status = document.getElementById("status");
  var probeButton = document.getElementById("networkProbe");
  var activeRequest = null;

  document.getElementById("about").addEventListener("click", function () {
    status.textContent = "أبو عزت ريسيفر — إصدار LG تجريبي. محرك الاستقبال والتشغيل وربط AboEzzat Cast لم يتم تفعيله بعد.";
  });

  document.getElementById("help").addEventListener("click", function () {
    status.textContent = "اختبار الشبكة يفتح منفذ TCP مؤقتاً لمدة 12 ثانية فقط. وصّل الهاتف على نفس شبكة التلفزيون واستخدم عنوان IP والمنفذ الظاهرين أثناء الاختبار.";
  });

  function describeAddresses(addresses) {
    if (!addresses || !addresses.length) return "لم يتمكن النظام من تحديد عنوان IPv4.";
    return addresses.map(function (item) { return item.address; }).join(" ، ");
  }

  function handleProbeResponse(response) {
    if (!response) return;
    if (response.returnValue === false) {
      status.textContent = "تعذر تشغيل اختبار الشبكة: " + (response.errorText || "خطأ غير معروف");
      probeButton.disabled = false;
      activeRequest = null;
      return;
    }
    if (response.phase === "listening") {
      status.textContent = "اختبار الشبكة يعمل الآن لمدة 12 ثانية. عناوين التلفزيون: " +
        describeAddresses(response.addresses) + " — منفذ TCP: " + response.tcpPort +
        ". جرّب الاتصال من الهاتف الآن. لا يوجد تشغيل وسائط أو اقتران في هذا الاختبار.";
      return;
    }
    if (response.phase === "progress") {
      status.textContent = "تم استقبال اتصال TCP من جهاز آخر بنجاح. ما زال اختبار UDP جارياً.";
      return;
    }
    if (response.phase === "complete") {
      status.textContent = "انتهى الاختبار. TCP فتح المنفذ: " + (response.tcpBound ? "نعم" : "لا") +
        " — اتصال الهاتف وصل: " + (response.tcpAccepted ? "نعم" : "لا") +
        " — UDP bind: " + (response.udpBound ? "نعم" : "لا") +
        " — Multicast join: " + (response.udpMulticastJoined ? "نعم" : "لا") +
        " — Multicast send: " + (response.udpMulticastSent ? "نعم" : "لا") +
        " — Multicast receive محلي: " + (response.udpMulticastReceived ? "نعم" : "لا") +
        ". ملاحظة: الاستقبال المحلي قد يكون انعكاساً لحزمة الاختبار نفسها ولا يثبت وصول جهاز آخر.";
      probeButton.disabled = false;
      if (activeRequest && activeRequest.cancel) activeRequest.cancel();
      activeRequest = null;
    }
  }

  probeButton.addEventListener("click", function () {
    if (activeRequest) return;
    if (!window.webOS || !window.webOS.service || !window.webOS.service.request) {
      status.textContent = "مكتبة webOSTV.js غير متاحة على هذا الجهاز؛ لم يتم تشغيل الاختبار.";
      return;
    }
    probeButton.disabled = true;
    status.textContent = "جارٍ تجهيز اختبار الشبكة...";
    activeRequest = window.webOS.service.request("luna://com.aboezzat.receiver.webos.service/", {
      method: "runProbe",
      parameters: {},
      subscribe: true,
      resubscribe: false,
      onSuccess: handleProbeResponse,
      onFailure: function (error) {
        status.textContent = "فشل استدعاء خدمة اختبار الشبكة: " + (error && error.errorText ? error.errorText : "تعذر الاتصال بالخدمة");
        probeButton.disabled = false;
        activeRequest = null;
      }
    });
  });

  document.addEventListener("keydown", function (event) {
    if (event.key === "Backspace" || event.key === "Escape") {
      status.textContent = "أبو عزت ريسيفر — استخدم أزرار الشاشة للتنقل.";
    }
  });
}());
