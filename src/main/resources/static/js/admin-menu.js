(() => {
    const sidebar = document.querySelector('.sidebar');
    const toggle = document.querySelector('.mobile-menu-toggle');
    const backdrop = document.querySelector('.mobile-menu-backdrop');
    if (!sidebar || !toggle || !backdrop) return;
    document.body.appendChild(backdrop);
    const mobile = matchMedia('(max-width: 900px)');
    sidebar.id = 'admin-sidebar';
    sidebar.setAttribute('aria-label', 'Menu de administracion');
    const close = document.createElement('button');
    close.type = 'button';
    close.className = 'mobile-menu-close';
    close.setAttribute('aria-label', 'Cerrar menu');
    const icon = document.createElement('span');
    icon.className = 'material-symbols-rounded';
    icon.textContent = 'close';
    icon.setAttribute('aria-hidden', 'true');
    close.appendChild(icon);
    sidebar.prepend(close);
    document.documentElement.classList.add('admin-menu-ready');
    function setOpen(open, restoreFocus = false) {
        open = open && mobile.matches;
        document.body.classList.toggle('admin-menu-open', open);
        toggle.setAttribute('aria-expanded', String(open));
        toggle.setAttribute('aria-label', open ? 'Cerrar menu' : 'Abrir menu');
        backdrop.hidden = !open;
        sidebar.inert = mobile.matches && !open;
        if (open) close.focus();
        else if (restoreFocus) toggle.focus();
    }
    toggle.addEventListener('click', () => setOpen(toggle.getAttribute('aria-expanded') !== 'true'));
    close.addEventListener('click', () => setOpen(false, true));
    backdrop.addEventListener('click', () => setOpen(false, true));
    document.addEventListener('keydown', event => {
        if (!document.body.classList.contains('admin-menu-open')) return;
        if (event.key === 'Escape') { setOpen(false, true); return; }
        if (event.key === 'Tab') {
            const items = [...sidebar.querySelectorAll('a[href],button:not([disabled])')].filter(el => el.getClientRects().length);
            if (event.shiftKey && document.activeElement === items[0]) { event.preventDefault(); items.at(-1).focus(); }
            else if (!event.shiftKey && document.activeElement === items.at(-1)) { event.preventDefault(); items[0].focus(); }
        }
    });
    mobile.addEventListener('change', () => setOpen(false));
    setOpen(false);
})();
