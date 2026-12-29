package lab.tab;
import lab.tab.IMeter;
import android.os.ParcelFileDescriptor;
interface ILab {
    String probe() = 0;
    void begin(in ParcelFileDescriptor output, int channel, long deadlineNs, IMeter client) = 1;
    boolean stop() = 2;
    void commitWindow(long startNs, long endNs) = 3;
    void destroy() = 16777114;
}
