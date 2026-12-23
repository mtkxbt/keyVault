(function () {
  try {
    var pref = localStorage.getItem('keystone_theme') || 'system';
    var prefersDark =
      window.matchMedia &&
      window.matchMedia('(prefers-color-scheme: dark)').matches;
    var isDark = pref === 'dark' || (pref === 'system' && prefersDark);
    if (isDark) {
      document.documentElement.classList.add('dark');
      var meta = document.querySelector('meta[name="theme-color"]');
      if (meta) meta.setAttribute('content', '#18191c');
    }
  } catch (e) {}
})();
