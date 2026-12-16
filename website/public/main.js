// Fade sections in as they scroll into view.
(function () {
  var items = document.querySelectorAll(".reveal");
  if (!("IntersectionObserver" in window)) { items.forEach(function (el) { el.classList.add("in"); }); return; }
  var io = new IntersectionObserver(function (entries) {
    entries.forEach(function (e) { if (e.isIntersecting) { e.target.classList.add("in"); io.unobserve(e.target); } });
  }, { rootMargin: "0px 0px -8% 0px" });
  items.forEach(function (el) { io.observe(el); });

  // A few snowflakes on the "Falling effects" card.
  var snow = document.querySelector(".snow");
  if (snow) {
    for (var i = 0; i < 18; i++) {
      var f = document.createElement("i");
      var size = 3 + Math.random() * 5;
      f.style.left = Math.random() * 100 + "%";
      f.style.width = f.style.height = size + "px";
      f.style.animationDuration = 5 + Math.random() * 6 + "s";
      f.style.animationDelay = -Math.random() * 10 + "s";
      snow.appendChild(f);
    }
  }
})();
