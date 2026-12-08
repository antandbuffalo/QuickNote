package com.antandbuffalo.quicknote;

import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

import androidx.appcompat.widget.AppCompatEditText;

public class FlingEditText extends AppCompatEditText {
    private final OverScroller scroller;
    private final int minFlingVelocity;
    private final int maxFlingVelocity;
    private VelocityTracker velocityTracker;
    private boolean draggedVertically;

    public FlingEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        scroller = new OverScroller(context);
        ViewConfiguration configuration = ViewConfiguration.get(context);
        minFlingVelocity = configuration.getScaledMinimumFlingVelocity();
        maxFlingVelocity = configuration.getScaledMaximumFlingVelocity();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            scroller.forceFinished(true);
            stopTracking();
            draggedVertically = false;
            if (event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER) {
                velocityTracker = VelocityTracker.obtain();
            }
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN
                || (event.getMetaState() & KeyEvent.META_SHIFT_ON) != 0) {
            stopTracking();
        }

        if (velocityTracker != null) {
            velocityTracker.addMovement(event);
        }

        int previousScrollY = getScrollY();
        boolean handled = super.onTouchEvent(event);
        // Only add momentum when the native editor handled the gesture as a scroll.
        if (action == MotionEvent.ACTION_MOVE && previousScrollY != getScrollY()) {
            draggedVertically = true;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (velocityTracker != null && draggedVertically && !hasSelection()) {
                fling();
            }
            stopTracking();
        } else if (action == MotionEvent.ACTION_CANCEL) {
            stopTracking();
        }
        return handled;
    }

    @Override
    public boolean performLongClick() {
        stopTracking();
        return super.performLongClick();
    }

    private void fling() {
        velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
        float velocityY = velocityTracker.getYVelocity();
        if (Math.abs(velocityY) < minFlingVelocity
                || Math.abs(velocityY) <= Math.abs(velocityTracker.getXVelocity())) {
            return;
        }

        int velocity = Math.round(-velocityY);
        int scrollY = getScrollY();
        int maxScrollY = maxScrollY();
        if (velocity < 0 ? scrollY > 0 : scrollY < maxScrollY) {
            scroller.fling(0, scrollY, 0, velocity, 0, 0, 0, maxScrollY);
            postInvalidateOnAnimation();
        }
    }

    @Override
    public void computeScroll() {
        super.computeScroll();
        if (scroller.computeScrollOffset()) {
            scrollTo(getScrollX(), Math.min(scroller.getCurrY(), maxScrollY()));
            if (!scroller.isFinished()) {
                postInvalidateOnAnimation();
            }
        }
    }

    private int maxScrollY() {
        int viewportHeight = getHeight() - getTotalPaddingTop() - getTotalPaddingBottom();
        return Math.max(0, computeVerticalScrollRange() - viewportHeight);
    }

    private void stopTracking() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter);
        if (scroller != null) {
            scroller.forceFinished(true);
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        // Let the native editor keep the caret visible when the keyboard resizes the view.
        scroller.forceFinished(true);
    }

    @Override
    protected void onDetachedFromWindow() {
        scroller.forceFinished(true);
        stopTracking();
        super.onDetachedFromWindow();
    }
}
