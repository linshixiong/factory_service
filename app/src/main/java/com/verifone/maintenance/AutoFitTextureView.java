package com.verifone.maintenance;

import android.content.Context;
import android.util.AttributeSet;
import android.view.TextureView;

/**
 * A {@link TextureView} that can be adjusted to a specified aspect ratio.
 * Automatically scales the view to maintain the aspect ratio while fitting within the available space.
 */
public class AutoFitTextureView extends TextureView {

    /** Width component of the aspect ratio */
    private int ratioWidth = 0;

    /** Height component of the aspect ratio */
    private int ratioHeight = 0;

    public AutoFitTextureView(Context context) {
        this(context, null);
    }

    public AutoFitTextureView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AutoFitTextureView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public AutoFitTextureView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
    }

    /**
     * Sets the aspect ratio for this view. The view will be resized to match
     * this aspect ratio while staying within its parent's bounds.
     *
     * @param width  Relative horizontal size
     * @param height Relative vertical size
     * @throws IllegalArgumentException if width or height is negative
     */
    public void setAspectRatio(int width, int height) {
        if (width < 0 || height < 0) {
            throw new IllegalArgumentException("Size cannot be negative.");
        }
        ratioWidth = width;
        ratioHeight = height;
        requestLayout();
    }

    /**
     * Measures the view and its content to determine the measured width and height.
     * Applies the aspect ratio constraint if one has been set.
     */
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        if (0 == ratioWidth || 0 == ratioHeight) {
            // No aspect ratio set, use default dimensions
            setMeasuredDimension(width, height);
        } else {
            // Apply aspect ratio constraint
            if (width < height * ratioWidth / ratioHeight) {
                setMeasuredDimension(width, width * ratioHeight / ratioWidth);
            } else {
                setMeasuredDimension(height * ratioWidth / ratioHeight, height);
            }
        }
    }
}
