package com.es.browser;

/** Maps a drawer action to its icon so every row carries a real pictogram
 *  instead of a text glyph. */
public final class Icons {
    private Icons() {}

    public static int forAction(int action) {
        switch (action) {
            case Actions.TABS: return R.drawable.ic_tabs;
            case Actions.NEW_TAB: return R.drawable.ic_new_tab;
            case Actions.CLOSE_TAB: return R.drawable.ic_close_tab;
            case Actions.BACK: return R.drawable.ic_back;
            case Actions.FORWARD: return R.drawable.ic_forward;
            case Actions.HOME: return R.drawable.ic_home;
            case Actions.RELOAD: return R.drawable.ic_refresh;
            case Actions.TOP: return R.drawable.ic_top;
            case Actions.BOTTOM: return R.drawable.ic_bottom;
            case Actions.RELOAD_CLEAN: return R.drawable.ic_refresh_clean;
            case Actions.PAGE_SOURCE: return R.drawable.ic_page_source;
            case Actions.FIND_IN_PAGE: return R.drawable.ic_find;
            case Actions.READER_MODE: return R.drawable.ic_reader;
            case Actions.NIGHT: return R.drawable.ic_moon;
            case Actions.AUTO_DARK: return R.drawable.ic_contrast;
            case Actions.TEXT_ZOOM: return R.drawable.ic_zoom;
            case Actions.REFRESH_STYLE: return R.drawable.ic_palette;
            case Actions.PASSWORDS: return R.drawable.ic_lock;
            case Actions.AD_BLOCK: return R.drawable.ic_shield;
            case Actions.DOWNLOADS: return R.drawable.ic_download;
            case Actions.SCREENSHOT: return R.drawable.ic_screenshot;
            case Actions.HISTORY: return R.drawable.ic_history;
            case Actions.BOOKMARKS: return R.drawable.ic_star;
            case Actions.READ_LATER: return R.drawable.ic_bookmark;
            case Actions.ADD_BOOKMARK: return R.drawable.ic_add;
            case Actions.TRANSLATE: return R.drawable.ic_translate;
            case Actions.DESKTOP: return R.drawable.ic_desktop;
            case Actions.FULLSCREEN: return R.drawable.ic_fullscreen;
            case Actions.SAVE_PDF: return R.drawable.ic_print;
            case Actions.SHARE: return R.drawable.ic_share;
            case Actions.COPY: return R.drawable.ic_copy;
            case Actions.USER_SCRIPTS: return R.drawable.ic_script;
            case Actions.NO_HISTORY: return R.drawable.ic_no_history;
            case Actions.CLEAR_DATA: return R.drawable.ic_trash;
            case Actions.EXTENSIONS: return R.drawable.ic_puzzle;
            case Actions.INSTALL_EXTENSION: return R.drawable.ic_add;
            case Actions.TERMINAL: return R.drawable.ic_script;
            default: return R.drawable.ic_info;
        }
    }
}
