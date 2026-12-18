package com.es.browser;

/**
 * The stylesheet of the reading mode.
 *
 * <p>Both the app's reading mode and the built-in reading extension use this
 * one sheet, so they look exactly the same. The rules are written to win over
 * the page: the text keeps a dark colour on a light sheet even when the site
 * forces white text, and only real chrome (navigation, adverts, cookie bars)
 * is hidden — never the content itself.
 */
public final class ReaderStyle {

    private ReaderStyle() {}

    /** The shared sheet. Injected as a stylesheet, never as a script. */
    public static final String CSS =
            /* The sheet and the reading column. */
            "html{background:#F7F4ED!important;}"
            + "html body{"
            + "font-family:Georgia,'Times New Roman',serif!important;"
            + "font-size:19px!important;line-height:1.9!important;"
            + "color:#1B2430!important;background:#F7F4ED!important;"
            + "max-width:740px!important;margin:0 auto!important;"
            + "padding:86px 22px 72px!important;"
            + "text-shadow:none!important;overflow-wrap:break-word!important;}"

            /* Every element inherits the readable colour. The attribute
               selector carries one class of specificity, so it beats the
               one-class rules that sites ship with !important — white text
               never vanishes into the light sheet. */
            + "html body [class],html body :not([class]){"
            + "color:#1B2430!important;-webkit-text-fill-color:currentColor!important;"
            + "background-color:transparent!important;background-image:none!important;"
            + "text-shadow:none!important;font-family:inherit!important;"
            + "float:none!important;overflow-wrap:break-word!important;}"

            /* Links keep a colour of their own so they stay recognisable. */
            + "html body a[href],html body a:not([class]){"
            + "color:#0E6F7E!important;text-decoration:underline!important;}"

            /* Headings, quotes and code. */
            + "html body h1[class],html body h1:not([class]),"
            + "html body h2[class],html body h2:not([class]),"
            + "html body h3[class],html body h3:not([class]),"
            + "html body h4[class],html body h4:not([class]),"
            + "html body h5[class],html body h5:not([class]),"
            + "html body h6[class],html body h6:not([class]){"
            + "color:#101B2B!important;line-height:1.4!important;margin:1.3em 0 .55em!important;}"
            + "html body blockquote[class],html body blockquote:not([class]){"
            + "border-inline-start:3px solid #C9BFA8!important;margin:1.2em 0!important;"
            + "padding-inline-start:16px!important;color:#3A4756!important;}"
            + "html body pre[class],html body pre:not([class]){"
            + "background:#EDE8DC!important;overflow-x:auto!important;padding:12px!important;"
            + "border-radius:10px!important;font-size:15px!important;line-height:1.6!important;}"

            /* Media keeps its shape and never leaves the column. */
            + "html body img[class],html body img:not([class]),"
            + "html body video[class],html body video:not([class]),"
            + "html body svg[class],html body svg:not([class]),"
            + "html body canvas[class],html body canvas:not([class]),"
            + "html body iframe[class],html body iframe:not([class]){"
            + "max-width:100%!important;height:auto!important;}"
            + "html body table[class],html body table:not([class]){"
            + "width:auto!important;max-width:100%!important;display:block!important;"
            + "overflow-x:auto!important;}"

            /* Only the chrome is hidden. The old sheet matched any class that
               contained "ad", which also ate badges, download buttons and
               padding helpers, so the text of the article disappeared. */
            + "html body nav,html body header,html body footer,html body aside,"
            + "html body form,html body dialog,html body [role='banner'],"
            + "html body [role='navigation'],html body [role='complementary'],"
            + "html body [aria-label='Advertisement'],"
            + "html body [class~='advertisement'],html body [id~='advertisement'],"
            + "html body [class~='ads'],html body [id~='ads'],"
            + "html body [class~='ad-container'],html body [id~='ad-container'],"
            + "html body [class*='cookie-banner'],html body [id*='cookie-banner'],"
            + "html body [class*='newsletter'],html body [id*='newsletter'],"
            + "html body [class*='paywall'],html body [id*='paywall'],"
            + "html body [class*='social-share'],html body [id*='social-share'],"
            + "html body [class*='share-button'],html body [id*='share-button'],"
            + "html body [class*='related-post'],html body [id*='related-post'],"
            + "html body [class*='popup-overlay'],html body [id*='popup-overlay'],"
            + "html body [class*='modal-overlay'],html body [id*='modal-overlay']{"
            + "display:none!important;}"

            /* Selection inside the sheet. */
            + "html body ::selection{background:#2BD4C0!important;color:#062320!important;}";
}
