importScripts("https://cdn.onesignal.com/sdks/web/v16/OneSignalSDK.sw.js");

const DARSBOX_SW_CACHE = "darsbox-sw-v2";
const DARSBOX_HOME_URL = "https://darsbox.github.io/DarsBox/";

self.addEventListener("install", function(event) {
  self.skipWaiting();
  event.waitUntil(
    caches.open(DARSBOX_SW_CACHE).catch(function() {})
  );
});

self.addEventListener("activate", function(event) {
  event.waitUntil(
    caches.keys().then(function(keys) {
      return Promise.all(
        keys.map(function(key) {
          if (key !== DARSBOX_SW_CACHE && key.indexOf("darsbox-") === 0) {
            return caches.delete(key);
          }
        })
      );
    }).then(function() {
      return self.clients.claim();
    })
  );
});

self.addEventListener("notificationclick", function(event) {
  if (event.notification) {
    event.notification.close();
  }

  const targetUrl = (event.notification && event.notification.data && event.notification.data.url)
    ? event.notification.data.url
    : DARSBOX_HOME_URL;

  event.waitUntil(
    clients.matchAll({ type: "window", includeUncontrolled: true }).then(function(clientList) {
      for (let i = 0; i < clientList.length; i++) {
        const client = clientList[i];
        if ("focus" in client) {
          return client.focus();
        }
      }
      if (clients.openWindow) {
        return clients.openWindow(targetUrl);
      }
    })
  );
});

self.addEventListener("fetch", function() {});
