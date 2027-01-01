// Keep the extension visible even when space only permits an ellipsis for the stem.
// Preserve the exact name as text, including for confirmation and screen readers.
function setFileLabel(label,name) {
  label.classList.add('mobile-file-label');
  label.title=name;
  const dot=name.lastIndexOf('.');
  const split=dot>0 && name.length-dot<=40 ? dot : name.length;
  const stem=document.createElement('bdi');
  stem.textContent=name.slice(0,split);
  label.replaceChildren(stem);
  if (split<name.length) label.append(name.slice(split));
}
