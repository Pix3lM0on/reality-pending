package dev.realitypending.fabric1211.sodium0613;

/** One reusable carrier per mesh worker; scoped with try/finally around jobs and emissions. */
public final class EmissionContext {
    public static final ThreadLocal<EmissionContext> LOCAL = ThreadLocal.withInitial(EmissionContext::new);
    public LiveCatalog catalog;
    public int word;
    public SearchLayout.Builder builder;
    public final SearchLayout.Builder scratch = new SearchLayout.Builder();
    public int tag(int rawWord) { return rawWord == 0 || builder == null ? 0 : builder.tag(rawWord); }
    private EmissionContext() { }
}
