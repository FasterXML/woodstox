package com.ctc.wstx.dtd;

/**
 * Model class that represents one or more repetitions of its submodel.
 *<p>
 * Differs from {@link StarModel} only in that it is nullable only if its
 * submodel is. Used instead of rewriting <code>x+</code> as
 * <code>x, x*</code>, since that requires a copy of the submodel, making size
 * of the model exponential in nesting depth of '+' groups.
 *
 * @since 7.4
 */
public class OneOrMoreModel
    extends StarModel
{
    public OneOrMoreModel(ModelNode model) {
        super(model);
    }

    @Override
    public ModelNode cloneModel() {
        return new OneOrMoreModel(mModel.cloneModel());
    }

    @Override
    public boolean isNullable() {
        return mModel.isNullable();
    }

    @Override
    public String toString() {
        return mModel.toString() + "+";
    }
}
