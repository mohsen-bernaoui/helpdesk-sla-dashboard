// Runs before the first paint, so someone using the dark theme never sees a light flash.
(function () {
  var saved = localStorage.getItem('helpdesk.theme');
  var dark = saved ? saved === 'dark' : matchMedia('(prefers-color-scheme: dark)').matches;
  document.documentElement.classList.toggle('dark', dark);
})();
