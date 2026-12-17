/* Attach browser-only demo actions to the original login and registration layout. */
(() => {
  const auth=window.ToresyokuDemoAuth, login=document.getElementById('demo-login'), signup=document.getElementById('demo-signup');
  const params=new URLSearchParams(location.search);
  if (login) {
    if (params.has('signedUp')) {
      document.getElementById('auth-signedUp').hidden=false;
      document.getElementById('username').value=auth.pendingId();
    }
    if (params.has('logout')) document.getElementById('auth-logout').hidden=false;
    login.addEventListener('submit',event=>{
      event.preventDefault();
      const error=document.getElementById('auth-error');
      try {
        if (!auth.login(login.elements.username.value.trim(),login.elements.password.value)) {error.hidden=false;return;}
        location.href='dashboard.html';
      } catch {error.textContent='ブラウザの保存機能を有効にしてからお試しください。';error.hidden=false;}
    });
  }
  if (signup) signup.addEventListener('submit',event=>{
    event.preventDefault();
    const error=document.getElementById('auth-signup-error');
    try{auth.register(Object.fromEntries(new FormData(signup)));location.href='index.html?signedUp';}
    catch(e){error.textContent=e.message||'登録できませんでした。';error.hidden=false;error.scrollIntoView({block:'center'});}
  });
})();
