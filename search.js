// Static docs search: loads the index built with the site (docs/search-index.json)
// and ranks pages by how often the query words occur. No dependencies.
(function () {
  "use strict";

  var input = document.getElementById("search-q");
  var form = document.querySelector(".search-form");
  var status = document.getElementById("search-status");
  var results = document.getElementById("search-results");
  if (!input || !form || !status || !results) {
    return;
  }

  var entries = null;

  function escapeHtml(text) {
    return text.replace(/[&<>"']/g, function (ch) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[ch];
    });
  }

  function words(query) {
    return query.toLowerCase().split(/[^a-z0-9_]+/).filter(Boolean);
  }

  function countWord(text, word) {
    var found = 0;
    var at = text.indexOf(word);
    while (at !== -1) {
      found += 1;
      at = text.indexOf(word, at + word.length);
    }
    return found;
  }

  function snippet(text, queryWords) {
    var lower = text.toLowerCase();
    var at = -1;
    for (var i = 0; i < queryWords.length; i += 1) {
      var pos = lower.indexOf(queryWords[i]);
      if (pos !== -1 && (at === -1 || pos < at)) {
        at = pos;
      }
    }
    if (at === -1) {
      return text.slice(0, 160);
    }
    var start = Math.max(0, at - 60);
    var end = Math.min(text.length, at + 120);
    return (start > 0 ? "..." : "") + text.slice(start, end) + (end < text.length ? "..." : "");
  }

  function render(query) {
    var queryWords = words(query);
    if (!queryWords.length) {
      status.textContent = "";
      results.textContent = "";
      return;
    }
    if (!entries) {
      status.textContent = "Loading the search index...";
      return;
    }
    var scored = [];
    for (var i = 0; i < entries.length; i += 1) {
      var entry = entries[i];
      var haystack = (entry.title + " " + entry.text).toLowerCase();
      var score = 0;
      for (var j = 0; j < queryWords.length; j += 1) {
        score += countWord(haystack, queryWords[j]);
      }
      if (score > 0) {
        scored.push({ entry: entry, score: score });
      }
    }
    scored.sort(function (a, b) {
      return b.score - a.score;
    });
    results.textContent = "";
    if (!scored.length) {
      status.textContent = "No pages match " + JSON.stringify(query) + ".";
      return;
    }
    status.textContent =
      scored.length + (scored.length === 1 ? " page" : " pages") + " match " + JSON.stringify(query) + ".";
    scored.slice(0, 20).forEach(function (hit) {
      var item = document.createElement("li");
      var link = document.createElement("a");
      link.href = hit.entry.url;
      link.textContent = hit.entry.title;
      var excerpt = document.createElement("p");
      excerpt.textContent = snippet(hit.entry.text, queryWords);
      item.appendChild(link);
      item.appendChild(excerpt);
      results.appendChild(item);
    });
  }

  function run(query) {
    if (!entries) {
      status.textContent = "Loading the search index...";
      return;
    }
    render(query);
  }

  form.addEventListener("submit", function (event) {
    event.preventDefault();
    run(input.value);
  });

  input.addEventListener("input", function () {
    run(input.value);
  });

  fetch("search-index.json")
    .then(function (response) {
      if (!response.ok) {
        throw new Error("search index unavailable");
      }
      return response.json();
    })
    .then(function (loaded) {
      entries = loaded;
      var initial = new URLSearchParams(window.location.search).get("q") || "";
      if (initial) {
        input.value = initial;
      }
      render(initial);
    })
    .catch(function () {
      status.textContent = "The search index could not be loaded.";
    });
})();
